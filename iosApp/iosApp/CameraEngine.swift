import AVFoundation
import CoreVideo
import Metal
import QuartzCore
import Shared
import UIKit

/// AVFoundation frames through `FilterRenderer` onto a Metal layer. Capture, drawing and all
/// state below run on `queue`; the public methods may be called from any thread.
final class CameraEngine: NSObject, IosCameraEngine {
    let view: UIView
    private let layer: CAMetalLayer
    private let renderer: FilterRenderer?
    private let listener: IosCameraListener
    private let queue = DispatchQueue(label: "tintly.camera", qos: .userInteractive)

    // Queue state
    private let session = AVCaptureSession()
    private let output = AVCaptureVideoDataOutput()
    private var textureCache: CVMetalTextureCache?
    private var isRunning = false
    private var configuredFront: Bool?
    private var captureRequested = false
    private var filterId = Filters.shared.default_.id
    private let displayStats = FrameStats(capacity: 30)
    private let perfStats = FrameStats(capacity: 600)
    private let captureStats = CaptureStats(windowNs: 1_000_000_000)
    private var lastDisplayReport = 0.0
    private var lastPerfReport = 0.0
    /// When the preview last came to the front; nil once its first frame is drawn.
    private var startedAt: Double?
    private var stillTimer: DispatchSourceTimer?

    init(renderer: FilterRenderer?, listener: IosCameraListener) {
        let view = MetalPreviewView(device: renderer?.device)
        self.view = view
        self.layer = view.metalLayer
        self.renderer = renderer
        self.listener = listener
        super.init()
        if let device = renderer?.device {
            CVMetalTextureCacheCreate(nil, nil, device, nil, &textureCache)
        }
        output.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
        output.alwaysDiscardsLateVideoFrames = true
        output.setSampleBufferDelegate(self, queue: queue)
    }

    func start(front: Bool) {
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
            if !session.isRunning { session.startRunning() }
        }
    }

    func stop() {
        queue.async { [self] in
            isRunning = false
            stillTimer?.cancel()
            stillTimer = nil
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

    private static func camera(front: Bool) -> AVCaptureDevice? {
        AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: front ? .front : .back)
    }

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
        try camera.lockForConfiguration()
        defer { camera.unlockForConfiguration() }
        camera.activeFormat = format // also sets the session preset to inputPriority
        camera.activeColorSpace = .sRGB
        camera.activeVideoMinFrameDuration = CMTime(value: 1, timescale: 30)
        camera.activeVideoMaxFrameDuration = CMTime(value: 1, timescale: 30)
    }

    /// Upright portrait frames; the front camera is mirrored, as on Android.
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
    private func draw(_ source: MTLTexture, keepAlive: AnyObject?) {
        let start = CACurrentMediaTime()
        guard isRunning, let renderer,
              layer.drawableSize.width > 0,
              let drawable = layer.nextDrawable(),
              let commands = renderer.queue.makeCommandBuffer() else { return }
        if let s = captureStats.onFrame(frameNs: Int64(start * 1e9)) {
            NSLog("TintlyPerf capture renderThreadMs=%.2f longestFrameMs=%.2f", s.renderThreadMs, s.longestFrameMs)
        }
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
    static func photoSize(sourceWidth: Int, sourceHeight: Int) -> (width: Int, height: Int) {
        let unit = min(sourceWidth / 3, sourceHeight / 4)
        return (unit * 3, unit * 4)
    }

    private func logFirstFrame() {
        guard let startedAt else { return }
        self.startedAt = nil
        NSLog("TintlyPerf firstFrame sinceResumeMs=%.0f sinceProcessStartMs=%.0f",
              (CACurrentMediaTime() - startedAt) * 1000, Self.msSinceProcessStart())
    }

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

extension CameraEngine: AVCaptureVideoDataOutputSampleBufferDelegate {
    func captureOutput(_ output: AVCaptureOutput, didOutput sampleBuffer: CMSampleBuffer, from connection: AVCaptureConnection) {
        guard isRunning, let textureCache, let pixels = CMSampleBufferGetImageBuffer(sampleBuffer) else { return }
        autoreleasepool {
            var cached: CVMetalTexture?
            CVMetalTextureCacheCreateTextureFromImage(
                nil, textureCache, pixels, nil, FilterRenderer.pixelFormat,
                CVPixelBufferGetWidth(pixels), CVPixelBufferGetHeight(pixels), 0, &cached)
            guard let cached, let texture = CVMetalTextureGetTexture(cached) else { return }
            draw(texture, keepAlive: cached)
        }
    }
}
