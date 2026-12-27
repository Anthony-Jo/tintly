import AVFoundation
import CoreVideo
import Metal
import QuartzCore
import Shared
import UIKit

/// AVFoundation frames through `FilterRenderer` onto a Metal layer. Capture, drawing and all
/// state below run on `queue`; the public methods may be called from any thread.
///
/// Android의 `CameraPreview`(CameraX 연결)와 `FilterRenderer`(프레임마다 그리기)를 합친 역할이다.
/// 흐름: 카메라 → `captureOutput` → `draw` → 화면. 셔터를 눌렀으면 `draw`가 `takePhoto`도 부른다.
///
/// AVFoundation은 애플의 카메라·미디어 프레임워크로 Camera2와 CameraX의 자리에 있다.
/// `NSObject`는 Objective-C 객체의 최상위 클래스다. 카메라 콜백이 Objective-C 방식이라 상속이 필요하다.
final class CameraEngine: NSObject, IosCameraEngine {
    let view: UIView
    private let layer: CAMetalLayer
    private let renderer: FilterRenderer?
    private let listener: IosCameraListener
    // 맡긴 일을 하나씩 차례로 실행하는 줄. HandlerThread나 newSingleThreadExecutor와 비슷하다.
    // 아래 상태는 모두 이 큐에서만 읽고 쓰므로 잠금이나 @Volatile이 필요 없다. qos는 우선순위다.
    private let queue = DispatchQueue(label: "tintly.camera", qos: .userInteractive)

    // Queue state
    // session이 입력(카메라)과 출력(프레임 콜백)을 잇는다. bindToLifecycle로 묶는 것을 여기서는 직접 한다.
    // AVCaptureVideoDataOutput은 프레임을 하나씩 콜백으로 준다. CameraX의 ImageAnalysis와 비슷하다.
    private let session = AVCaptureSession()
    private let output = AVCaptureVideoDataOutput()
    // 카메라 버퍼를 복사하지 않고 Metal 텍스처로 쓰게 해 준다. Android에서 SurfaceTexture가 하는 일이다.
    private var textureCache: CVMetalTextureCache?
    private var isRunning = false
    // 지금 연결된 카메라. nil은 아직 연결하지 않았거나 실패했다는 뜻이다.
    private var configuredFront: Bool?
    private var captureRequested = false
    // FrameStats와 CaptureStats는 Android와 함께 쓰는 :filter-core의 Kotlin 클래스다.
    private var filterId = Filters.shared.default_.id
    private let displayStats = FrameStats(capacity: 30)
    private let perfStats = FrameStats(capacity: 600)
    private let captureStats = CaptureStats(windowNs: 1_000_000_000)
    private var lastDisplayReport = 0.0
    private var lastPerfReport = 0.0
    /// When the preview last came to the front; nil once its first frame is drawn.
    private var startedAt: Double?
    // 카메라가 없는 시뮬레이터에서만 쓰는 타이머.
    private var stillTimer: DispatchSourceTimer?

    init(renderer: FilterRenderer?, listener: IosCameraListener) {
        let view = MetalPreviewView(device: renderer?.device)
        self.view = view
        self.layer = view.metalLayer
        self.renderer = renderer
        self.listener = listener
        // Swift는 자기 속성을 모두 채운 다음에 부모 생성자를 부른다. self는 그 뒤부터 쓸 수 있다.
        super.init()
        if let device = renderer?.device {
            // C 함수라 결과를 돌려주는 대신 &로 넘긴 변수에 채워 준다.
            CVMetalTextureCacheCreate(nil, nil, device, nil, &textureCache)
        }
        // 카메라의 YUV 대신 셰이더가 바로 읽을 수 있는 BGRA로 달라고 한다.
        // 그리기가 밀리면 늦은 프레임은 버린다. ImageAnalysis의 STRATEGY_KEEP_ONLY_LATEST와 비슷하다.
        // setSampleBufferDelegate는 콜백 등록이고, 콜백(맨 아래 captureOutput)은 queue에서 불린다.
        output.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
        output.alwaysDiscardsLateVideoFrames = true
        output.setSampleBufferDelegate(self, queue: queue)
    }

    /// 앱이 앞으로 오거나 카메라를 바꿀 때 Kotlin(`IosCameraPreview`)이 부른다.
    func start(front: Bool) {
        // 부팅 뒤 흐른 시간(초). SystemClock처럼 사용자가 시계를 바꿔도 영향을 받지 않는다.
        // queue.async는 handler.post { }와 같다. [self]는 람다가 self를 잡는다는 표시로, 안에서 self.를 생략하게 해 준다.
        let now = CACurrentMediaTime()
        queue.async { [self] in
            isRunning = true
            startedAt = now
            resetStats()
            guard let camera = Self.camera(front: front) else {
                startStillPicture()
                return
            }
            if configuredFront != front { configure(camera, front: front) }
            // startRunning은 카메라가 켜질 때까지 스레드를 막는다. 메인 스레드에서 부르면 안 되는 이유다.
            if !session.isRunning { session.startRunning() }
        }
    }

    /// 앱이 뒤로 가거나 화면이 사라질 때 불린다.
    func stop() {
        queue.async { [self] in
            isRunning = false
            stillTimer?.cancel()
            stillTimer = nil
            // 셔터에는 반드시 한 번 답해야 한다. 답이 없으면 공통 ViewModel이 저장 중 상태에 머물러 셔터가 잠긴다.
            if captureRequested {
                captureRequested = false
                listener.onPhotoFailed(reason: "Preview stopped")
            }
            if session.isRunning { session.stopRunning() }
        }
    }

    func setFilter(id: String) {
        queue.async { [self] in
            filterId = id
            resetStats()
        }
    }

    func capture() {
        queue.async { [self] in
            if isRunning, renderer != nil {
                captureRequested = true // taken from the next frame
            } else {
                listener.onPhotoFailed(reason: "Preview not ready")
            }
        }
    }

    // MARK: - Camera

    /// 기본(광각) 카메라를 찾는다. CameraX의 `CameraSelector`에 해당하고, 시뮬레이터에서는 nil이다.
    private static func camera(front: Bool) -> AVCaptureDevice? {
        AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: front ? .front : .back)
    }

    /// 세션에 카메라를 연결한다. `unbindAll()` 다음에 `bindToLifecycle()`을 하는 것과 같다.
    ///
    /// begin과 commit 사이의 변경은 한꺼번에 적용된다. defer로 적었으므로 중간에 실패해도 commit은 실행된다.
    private func configure(_ camera: AVCaptureDevice, front: Bool) {
        session.beginConfiguration()
        defer { session.commitConfiguration() }
        session.inputs.forEach(session.removeInput)
        configuredFront = nil
        do {
            let input = try AVCaptureDeviceInput(device: camera)
            guard session.canAddInput(input) else { throw CocoaError(.featureUnsupported) }
            // The filters work on sRGB values, like Android's; do not switch to wide colour.
            session.automaticallyConfiguresCaptureDeviceForWideColor = false
            session.addInput(input)
            if !session.outputs.contains(output) {
                guard session.canAddOutput(output) else { throw CocoaError(.featureUnsupported) }
                session.addOutput(output)
            }
            try select4by3Format(on: camera)
            orient(front: front)
            configuredFront = front
        } catch {
            NSLog("Tintly: could not open the \(front ? "front" : "back") camera: \(error)")
        }
    }

    /// 1440x1920 upright at 30 fps, the same 3:4 picture as Android's preview.
    ///
    /// 센서가 지원하는 형식 목록에서 조건에 맞는 첫 번째를 고른다. 센서는 가로로 놓여 있어 크기가 1920x1440으로
    /// 나오고, 세로로 돌리는 것은 아래 `orient`에서 한다. 맞는 형식이 없으면 시스템이 정한 사진용 설정을 쓴다.
    private func select4by3Format(on camera: AVCaptureDevice) throws {
        let format = camera.formats.first { format in
            let size = CMVideoFormatDescriptionGetDimensions(format.formatDescription)
            let subtype = CMFormatDescriptionGetMediaSubType(format.formatDescription)
            return size.width == 1920 && size.height == 1440
                && subtype == kCVPixelFormatType_420YpCbCr8BiPlanarFullRange
                && format.supportedColorSpaces.contains(.sRGB)
                && format.videoSupportedFrameRateRanges.contains { $0.minFrameRate <= 30 && $0.maxFrameRate >= 30 }
        }
        guard let format else {
            session.sessionPreset = .photo
            return
        }
        // 카메라는 다른 앱과 함께 쓰는 장치라, 설정을 바꾸는 동안 독점 권한을 얻어야 한다.
        try camera.lockForConfiguration()
        defer { camera.unlockForConfiguration() }
        camera.activeFormat = format // also sets the session preset to inputPriority
        camera.activeColorSpace = .sRGB
        // CMTime은 분수로 적는 시간이다(1/30초). 프레임 간격의 최소와 최대를 같게 해서 30fps로 고정한다.
        camera.activeVideoMinFrameDuration = CMTime(value: 1, timescale: 30)
        camera.activeVideoMaxFrameDuration = CMTime(value: 1, timescale: 30)
    }

    /// Upright portrait frames; the front camera is mirrored, as on Android.
    ///
    /// `#available`은 `Build.VERSION.SDK_INT` 검사다. iOS 17에서 회전을 각도로 정하는 새 API가 나왔고,
    /// 이 앱은 iOS 16부터 지원하므로 둘 다 필요하다.
    private func orient(front: Bool) {
        guard let connection = output.connection(with: .video) else { return }
        if #available(iOS 17.0, *) {
            if connection.isVideoRotationAngleSupported(90) { connection.videoRotationAngle = 90 }
        } else if connection.isVideoOrientationSupported {
            connection.videoOrientation = .portrait
        }
        if connection.isVideoMirroringSupported {
            connection.automaticallyAdjustsVideoMirroring = false
            connection.isVideoMirrored = front
        }
    }

    // MARK: - Drawing

    /// `keepAlive` holds the camera's buffer until the GPU has read it.
    ///
    /// 프레임마다 불린다. Android의 `onDrawFrame`에 해당한다.
    private func draw(_ source: MTLTexture, keepAlive: AnyObject?) {
        let start = CACurrentMediaTime()
        // drawable은 화면에 내보낼 버퍼 한 장이다. 개수가 적어 쓰고 바로 돌려줘야 한다.
        // 남은 버퍼가 없으면 nextDrawable()이 잠시 기다리고, 끝내 얻지 못하면 nil이라 이 프레임을 건너뛴다.
        guard isRunning, let renderer,
              layer.drawableSize.width > 0,
              let drawable = layer.nextDrawable(),
              let commands = renderer.queue.makeCommandBuffer() else { return }
        // 촬영이 미리보기를 얼마나 멈추게 하는지 재는 로그. 동작에는 영향이 없다.
        if let s = captureStats.onFrame(frameNs: Int64(start * 1e9)) {
            NSLog("TintlyPerf capture renderThreadMs=%.2f longestFrameMs=%.2f", s.renderThreadMs, s.longestFrameMs)
        }
        // 그리기 명령을 적고, 끝나면 화면에 표시하도록 예약한 뒤(present), GPU로 보낸다(commit).
        // GLSurfaceView에서는 onDrawFrame이 끝나면 eglSwapBuffers가 저절로 불려 이 일을 한다.
        renderer.encode(source, filterId: filterId, to: drawable.texture, in: commands)
        commands.addCompletedHandler { _ in withExtendedLifetime(keepAlive) {} }
        commands.present(drawable)
        commands.commit()
        logFirstFrame()
        recordStats(start: start, end: CACurrentMediaTime())
        if captureRequested {
            captureRequested = false
            captureStats.onCapture(frameNs: Int64(start * 1e9))
            let captureStart = CACurrentMediaTime()
            takePhoto(source, renderer: renderer, keepAlive: keepAlive)
            captureStats.addRenderThreadTime(durationNs: Int64((CACurrentMediaTime() - captureStart) * 1e9))
        }
    }

    /// The same filter and framing as the preview, at the camera's own resolution. The preview
    /// carries on while the GPU draws the photo.
    ///
    /// 결과는 백그라운드 스레드에서 오고, `listener`를 거쳐 Kotlin의 ViewModel이 저장한다.
    /// `[listener]`는 람다가 self 대신 listener만 잡게 한다.
    private func takePhoto(_ source: MTLTexture, renderer: FilterRenderer, keepAlive: AnyObject?) {
        let (width, height) = Self.photoSize(sourceWidth: source.width, sourceHeight: source.height)
        renderer.renderToBytes(
            source, filterId: filterId, width: width, height: height, keepAlive: keepAlive
        ) { [listener] bgra in
            if let bgra {
                listener.onPhoto(bgraTopDown: bgra, width: Int32(width), height: Int32(height))
            } else {
                listener.onPhotoFailed(reason: "Rendering failed")
            }
        }
    }

    /// The largest upright 3:4 picture inside the source, matching the preview's shape.
    /// 정수 나눗셈이라 결과가 항상 정확히 3:4다. 값을 두 개 돌려주며 각각 이름이 있다.
    static func photoSize(sourceWidth: Int, sourceHeight: Int) -> (width: Int, height: Int) {
        let unit = min(sourceWidth / 3, sourceHeight / 4)
        return (unit * 3, unit * 4)
    }

    // 여기부터 memoryMb까지는 측정용이다. 로그는 Android와 같은 TintlyPerf 이름으로 남긴다.
    private func logFirstFrame() {
        guard let startedAt else { return }
        self.startedAt = nil
        NSLog("TintlyPerf firstFrame sinceResumeMs=%.0f sinceProcessStartMs=%.0f",
              (CACurrentMediaTime() - startedAt) * 1000, Self.msSinceProcessStart())
    }

    /// `Process.getStartElapsedRealtime()`에 해당하는 API가 없어 커널에 이 프로세스의 정보를 직접 묻는다(sysctl).
    private static func msSinceProcessStart() -> Double {
        var info = kinfo_proc()
        var size = MemoryLayout<kinfo_proc>.stride
        var query = [CTL_KERN, KERN_PROC, KERN_PROC_PID, getpid()]
        guard sysctl(&query, UInt32(query.count), &info, &size, nil, 0) == 0 else { return -1 }
        let started = info.kp_proc.p_un.__p_starttime
        return (Date().timeIntervalSince1970 - Double(started.tv_sec)) * 1000 - Double(started.tv_usec) / 1000
    }

    private func resetStats() {
        displayStats.reset()
        perfStats.reset()
        lastPerfReport = CACurrentMediaTime()
    }

    /// 화면에 보이는 FPS는 0.5초마다 Kotlin으로 보내고, 자세한 값은 5초마다 로그로 남긴다.
    private func recordStats(start: Double, end: Double) {
        let timestamp = Int64(start * 1e9)
        let duration = Int64((end - start) * 1e9)
        displayStats.onFrame(timestampNs: timestamp, drawDurationNs: duration)
        perfStats.onFrame(timestampNs: timestamp, drawDurationNs: duration)
        if start - lastDisplayReport >= 0.5 {
            lastDisplayReport = start
            if let summary = displayStats.summary() { listener.onFrameStats(summary: summary) }
        }
        if start - lastPerfReport >= 5 {
            lastPerfReport = start
            if let s = perfStats.summary() {
                let memory = Self.memoryMb()
                NSLog("TintlyPerf filter=%@ frames=%d fps=%.2f avgFrameMs=%.2f p95FrameMs=%.2f avgDrawMs=%.3f size=%.0fx%.0f memMb=%.1f peakMb=%.1f",
                      filterId, s.frames, s.fps, s.avgFrameMs, s.p95FrameMs, s.avgDrawMs,
                      layer.drawableSize.width, layer.drawableSize.height, memory.now, memory.peak)
            }
            perfStats.reset()
        }
    }

    /// The figure Xcode's memory gauge shows (physical footprint), and its highest value since launch.
    ///
    /// C로 된 커널 API(task_info)를 부른다. 이 함수는 정수 배열의 주소를 원하므로, withMemoryRebound로
    /// 구조체의 메모리를 정수 배열처럼 보이게 해서 넘긴다.
    private static func memoryMb() -> (now: Double, peak: Double) {
        var info = task_vm_info_data_t()
        var count = mach_msg_type_number_t(MemoryLayout<task_vm_info_data_t>.size / MemoryLayout<integer_t>.size)
        let result = withUnsafeMutablePointer(to: &info) { pointer in
            pointer.withMemoryRebound(to: integer_t.self, capacity: Int(count)) {
                task_info(mach_task_self_, task_flavor_t(TASK_VM_INFO), $0, &count)
            }
        }
        guard result == KERN_SUCCESS else { return (-1, -1) }
        return (Double(info.phys_footprint) / 1_048_576, Double(info.ledger_phys_footprint_peak) / 1_048_576)
    }

    // MARK: - Simulator

    /// No camera (the simulator): show the bundled sample photo at 30 fps instead.
    ///
    /// `[weak self]`는 self를 WeakReference로 잡는다. self가 타이머를, 타이머가 다시 self를 잡아
    /// 서로 해제되지 않는 것을 막는다. 타이머는 `resume()`을 불러야 움직이기 시작한다.
    private func startStillPicture() {
        guard stillTimer == nil, let renderer,
              let image = UIImage(data: SamplePhoto.shared.data())?.cgImage,
              let texture = renderer.makeTexture(from: image) else { return }
        let timer = DispatchSource.makeTimerSource(queue: queue)
        timer.schedule(deadline: .now(), repeating: 1.0 / 30)
        timer.setEventHandler { [weak self] in
            autoreleasepool { self?.draw(texture, keepAlive: nil) }
        }
        stillTimer = timer
        timer.resume()
    }
}

/// 카메라 콜백 인터페이스의 구현. Swift에서는 인터페이스마다 extension으로 나눠 적는 일이 많다.
/// delegate는 iOS에서 리스너를 부르는 이름이다.
extension CameraEngine: AVCaptureVideoDataOutputSampleBufferDelegate {
    /// 카메라 프레임이 올 때마다 `queue`에서 불린다.
    ///
    /// `CMSampleBuffer`는 `ImageProxy`처럼 프레임과 시각 정보를 함께 담고, 여기서는 그 안의 픽셀 버퍼만 쓴다.
    /// 카메라 버퍼는 개수가 정해져 있어 오래 잡고 있으면 새 프레임이 오지 않는다.
    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer, from connection: AVCaptureConnection) {
        guard isRunning, let textureCache, let pixels = CMSampleBufferGetImageBuffer(sampleBuffer) else { return }
        // Objective-C 임시 객체를 모아 두었다가 블록이 끝날 때 바로 해제한다. 프레임마다 쌓이지 않게 한다.
        autoreleasepool {
            var cached: CVMetalTexture?
            CVMetalTextureCacheCreateTextureFromImage(
                nil, textureCache, pixels, nil, FilterRenderer.pixelFormat,
                CVPixelBufferGetWidth(pixels), CVPixelBufferGetHeight(pixels), 0, &cached)
            guard let cached, let texture = CVMetalTextureGetTexture(cached) else { return }
            // texture는 카메라 버퍼를 그대로 가리킨다. GPU가 다 읽기 전에 버퍼가 재사용되지 않도록 cached도 함께 넘긴다.
            draw(texture, keepAlive: cached)
        }
    }
}
