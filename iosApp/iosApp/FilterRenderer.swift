import CoreGraphics
import Metal
import QuartzCore
import Shared
import simd

/// Draws a texture through one filter. The shaders come from the shared `FilterSpec`s, so the
/// filter maths is the same text Android compiles as GLSL.
///
/// Android의 `FilterRenderer`에서 OpenGL 부분만 떼어 낸 것과 같다. Metal은 애플의 GPU API이고 이렇게 대응한다.
/// - `MTLDevice`: GPU. EGL 컨텍스트처럼 모든 것을 여기서 만든다
/// - `MTLCommandQueue`: GPU에 일을 보내는 줄
/// - `MTLCommandBuffer`: 한 번에 보내는 명령 묶음. OpenGL은 호출이 바로 쌓이지만 Metal은 모아서 `commit()`한다
/// - `MTLRenderPipelineState`: 컴파일된 셰이더 한 쌍. `glCreateProgram`으로 만든 프로그램
/// - `MTLTexture`: 텍스처. 그릴 대상(프레임버퍼)도 텍스처다
final class FilterRenderer {
    /// 직접 정의한 예외. Swift에서는 `Error`를 따르는 타입이면 무엇이든 `throw`할 수 있다.
    enum RendererError: Error {
        case noDevice
        case missingFunction
    }

    /// 픽셀 하나가 파랑·초록·빨강·투명도 순서의 4바이트다. Android의 RGBA와 색 순서가 다르다.
    static let pixelFormat = MTLPixelFormat.bgra8Unorm

    let device: MTLDevice
    let queue: MTLCommandQueue
    /// 필터 id → 컴파일된 셰이더. `[키: 값]`은 Map 타입이다.
    private let pipelines: [String: MTLRenderPipelineState]

    /// 필터 6종의 셰이더를 미리 모두 컴파일한다. 그래서 필터를 바꿀 때는 어느 것을 쓸지만 바뀐다.
    init() throws {
        guard let device = MTLCreateSystemDefaultDevice(), let queue = device.makeCommandQueue() else {
            throw RendererError.noDevice
        }
        self.device = device
        self.queue = queue
        let compileStart = CACurrentMediaTime()
        var pipelines: [String: MTLRenderPipelineState] = [:]
        // Kotlin의 object는 Swift에서 .shared로 접근한다. 여기의 Filters와 MetalShaderSource는 :filter-core의 코드다.
        for spec in Filters.shared.all {
            let source = MetalShaderSource.shared.library(spec: spec, values: [:])
            // 셰이더 문자열을 컴파일한다(glCompileShader). 그 안에서 이름으로 정점·프래그먼트 함수를 꺼낸다.
            let library = try device.makeLibrary(source: source, options: nil)
            guard let vertex = library.makeFunction(name: MetalShaderSource.shared.VERTEX_FUNCTION),
                  let fragment = library.makeFunction(name: MetalShaderSource.shared.FRAGMENT_FUNCTION) else {
                throw RendererError.missingFunction
            }
            // 두 함수를 하나로 묶는다(glLinkProgram). 그릴 대상의 픽셀 형식도 이때 정해야 한다.
            let descriptor = MTLRenderPipelineDescriptor()
            descriptor.vertexFunction = vertex
            descriptor.fragmentFunction = fragment
            descriptor.colorAttachments[0].pixelFormat = Self.pixelFormat
            pipelines[spec.id] = try device.makeRenderPipelineState(descriptor: descriptor)
        }
        self.pipelines = pipelines
        NSLog("TintlyPerf shaders count=%d compileMs=%.1f mainThread=%d",
              pipelines.count, (CACurrentMediaTime() - compileStart) * 1000, Thread.isMainThread ? 1 : 0)
    }

    /// Fills `target` with `source` through the filter, cropping the source's centre to fit.
    ///
    /// Android의 `onDrawFrame`에서 `glUseProgram`부터 `glDrawArrays`까지에 해당한다. 여기서는 명령을 적기만 하고,
    /// 실제로 그리는 것은 부른 쪽이 `commands.commit()`을 한 다음이다.
    func encode(_ source: MTLTexture, filterId: String, to target: MTLTexture, in commands: MTLCommandBuffer) {
        // 어디에 그릴지 정한다(glBindFramebuffer). 전체를 덮어 그리므로 이전 내용은 지우지도 읽지도 않고(.dontCare),
        // 그린 결과는 남긴다(.store).
        let pass = MTLRenderPassDescriptor()
        pass.colorAttachments[0].texture = target
        pass.colorAttachments[0].loadAction = .dontCare
        pass.colorAttachments[0].storeAction = .store
        // 모르는 id면 기본 필터로 그린다. default는 Objective-C의 예약어라 Swift에서는 default_로 보인다.
        guard let pipeline = pipelines[filterId] ?? pipelines[Filters.shared.default_.id],
              let encoder = commands.makeRenderCommandEncoder(descriptor: pass) else { return }
        // 아래 순서대로 glUseProgram, glUniform4f, glBindTexture, glDrawArrays에 해당한다.
        // index 0은 셰이더의 [[buffer(0)]], [[texture(0)]]과 짝이다. &crop은 값의 주소를 넘긴다는 뜻이라 var여야 한다.
        // 꼭짓점 좌표는 셰이더가 번호(0~3)로 계산하므로 정점 버퍼가 따로 없다.
        var crop = Self.centreCrop(source: source, target: target)
        encoder.setRenderPipelineState(pipeline)
        encoder.setVertexBytes(&crop, length: MemoryLayout<SIMD4<Float>>.size, index: 0)
        encoder.setFragmentTexture(source, index: 0)
        encoder.drawPrimitives(type: .triangleStrip, vertexStart: 0, vertexCount: 4)
        encoder.endEncoding()
    }

    /// Draws offscreen and waits; returns BGRA rows, top row first.
    ///
    /// 필터 버튼 이미지용. 기다리는 동안 스레드가 멈추므로 백그라운드에서만 부른다.
    func renderToBytes(_ source: MTLTexture, filterId: String, width: Int, height: Int) -> Data? {
        guard let (commands, target) = encodeOffscreen(source, filterId: filterId, width: width, height: height) else { return nil }
        commands.commit()
        commands.waitUntilCompleted()
        return commands.status == .completed ? Self.bytes(of: target) : nil
    }

    /// The same without waiting: `completion` runs once, on a background queue. `keepAlive` holds
    /// the source's memory until the GPU has read it.
    ///
    /// 촬영용. Android의 `FrameReadback`과 같은 목적으로, 카메라 스레드가 GPU를 기다리지 않게 한다.
    /// `@escaping`은 이 람다가 함수가 끝난 뒤에 불린다는 표시다.
    func renderToBytes(
        _ source: MTLTexture, filterId: String, width: Int, height: Int, keepAlive: AnyObject?,
        completion: @escaping (Data?) -> Void
    ) {
        guard let (commands, target) = encodeOffscreen(source, filterId: filterId, width: width, height: height) else {
            completion(nil)
            return
        }
        commands.addCompletedHandler { commands in
            // 이 람다가 keepAlive를 잡고 있으므로 GPU가 끝날 때까지 카메라 버퍼가 해제되지 않는다.
            // 컴파일러가 "안 쓰는 변수"로 보고 일찍 놓지 않도록 여기서 쓰는 것처럼 표시한다.
            withExtendedLifetime(keepAlive) {}
            let succeeded = commands.status == .completed
            // Copying takes a while; Metal's own callback thread should not be held up.
            // 시스템이 관리하는 백그라운드 스레드 풀에서 실행한다. launch(Dispatchers.Default)와 비슷하다.
            DispatchQueue.global(qos: .userInitiated).async {
                completion(succeeded ? Self.bytes(of: target) : nil)
            }
        }
        commands.commit()
    }

    /// 화면 대신 새로 만든 텍스처에 그리는 명령을 준비한다. 값 두 개를 묶은 `( , )?`는 Pair?와 같다.
    private func encodeOffscreen(
        _ source: MTLTexture, filterId: String, width: Int, height: Int
    ) -> (MTLCommandBuffer, MTLTexture)? {
        let descriptor = MTLTextureDescriptor.texture2DDescriptor(
            pixelFormat: Self.pixelFormat, width: width, height: height, mipmapped: false)
        // .shared는 CPU와 GPU가 함께 접근하는 메모리다. 그래서 다 그린 뒤 픽셀을 바로 읽을 수 있다.
        descriptor.usage = [.renderTarget, .shaderRead]
        descriptor.storageMode = .shared
        guard let target = device.makeTexture(descriptor: descriptor),
              let commands = queue.makeCommandBuffer() else { return nil }
        encode(source, filterId: filterId, to: target, in: commands)
        return (commands, target)
    }

    /// 텍스처의 픽셀을 CPU 메모리로 복사한다. `glReadPixels`와 달리 윗줄부터 나오므로 뒤집을 필요가 없다.
    private static func bytes(of texture: MTLTexture) -> Data {
        let rowBytes = texture.width * 4
        var bytes = Data(count: rowBytes * texture.height)
        // Metal은 C 방식의 메모리 주소를 요구한다. 이 블록 안에서만 유효한 주소(buffer)를 받는다.
        bytes.withUnsafeMutableBytes { buffer in
            texture.getBytes(
                buffer.baseAddress!, bytesPerRow: rowBytes,
                from: MTLRegionMake2D(0, 0, texture.width, texture.height), mipmapLevel: 0)
        }
        return bytes
    }

    /// 디코딩된 이미지를 텍스처로 올린다. `GLUtils.texImage2D`에 해당한다.
    ///
    /// `CGImage`는 Bitmap, `CGContext`는 Canvas와 비슷하다. 픽셀 배열 위에 이미지를 sRGB·BGRA로 한 번 그려서
    /// 원본 파일의 형식과 상관없이 같은 형식으로 맞춘다.
    func makeTexture(from image: CGImage) -> MTLTexture? {
        let (width, height) = (image.width, image.height)
        var pixels = [UInt8](repeating: 0, count: width * height * 4)
        let bitmapInfo = CGImageAlphaInfo.noneSkipFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue
        guard let space = CGColorSpace(name: CGColorSpace.sRGB),
              let context = CGContext(
                  data: &pixels, width: width, height: height, bitsPerComponent: 8,
                  bytesPerRow: width * 4, space: space, bitmapInfo: bitmapInfo) else { return nil }
        context.draw(image, in: CGRect(x: 0, y: 0, width: width, height: height))
        return makeTexture(bgra: pixels, width: width, height: height)
    }

    /// BGRA 픽셀 배열로 텍스처를 만든다. 테스트에서는 이 함수를 직접 부른다.
    func makeTexture(bgra pixels: [UInt8], width: Int, height: Int) -> MTLTexture? {
        let descriptor = MTLTextureDescriptor.texture2DDescriptor(
            pixelFormat: Self.pixelFormat, width: width, height: height, mipmapped: false)
        descriptor.usage = .shaderRead
        descriptor.storageMode = .shared
        guard let texture = device.makeTexture(descriptor: descriptor) else { return nil }
        texture.replace(
            region: MTLRegionMake2D(0, 0, width, height), mipmapLevel: 0,
            withBytes: pixels, bytesPerRow: width * 4)
        return texture
    }

    /// (scale.xy, offset.xy) that keeps the source's proportions inside the target.
    ///
    /// ImageView의 `centerCrop`과 같은 계산이다. 넘치는 방향만 scale을 1보다 작게 하고 남는 부분을 양쪽에서 똑같이 자른다.
    /// `SIMD4<Float>`는 셰이더의 float4(vec4)와 메모리 모양이 같은 타입이다.
    static func centreCrop(source: MTLTexture, target: MTLTexture) -> SIMD4<Float> {
        let sourceAspect = Float(source.width) / Float(source.height)
        let targetAspect = Float(target.width) / Float(target.height)
        let scale = sourceAspect > targetAspect
            ? SIMD2<Float>(targetAspect / sourceAspect, 1)
            : SIMD2<Float>(1, sourceAspect / targetAspect)
        let offset = (SIMD2<Float>(1, 1) - scale) / 2
        return SIMD4<Float>(scale.x, scale.y, offset.x, offset.y)
    }
}
