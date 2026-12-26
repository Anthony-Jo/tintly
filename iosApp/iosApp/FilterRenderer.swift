import CoreGraphics
import Metal
import Shared
import simd

/// Draws a texture through one filter. The shaders come from the shared `FilterSpec`s, so the
/// filter maths is the same text Android compiles as GLSL.
final class FilterRenderer {
    enum RendererError: Error {
        case noDevice
        case missingFunction
    }

    static let pixelFormat = MTLPixelFormat.bgra8Unorm

    let device: MTLDevice
    let queue: MTLCommandQueue
    private let pipelines: [String: MTLRenderPipelineState]

    init() throws {
        guard let device = MTLCreateSystemDefaultDevice(), let queue = device.makeCommandQueue() else {
            throw RendererError.noDevice
        }
        self.device = device
        self.queue = queue
        var pipelines: [String: MTLRenderPipelineState] = [:]
        for spec in Filters.shared.all {
            let source = MetalShaderSource.shared.library(spec: spec, values: [:])
            let library = try device.makeLibrary(source: source, options: nil)
            guard let vertex = library.makeFunction(name: MetalShaderSource.shared.VERTEX_FUNCTION),
                  let fragment = library.makeFunction(name: MetalShaderSource.shared.FRAGMENT_FUNCTION) else {
                throw RendererError.missingFunction
            }
            let descriptor = MTLRenderPipelineDescriptor()
            descriptor.vertexFunction = vertex
            descriptor.fragmentFunction = fragment
            descriptor.colorAttachments[0].pixelFormat = Self.pixelFormat
            pipelines[spec.id] = try device.makeRenderPipelineState(descriptor: descriptor)
        }
        self.pipelines = pipelines
    }

    /// Fills `target` with `source` through the filter, cropping the source's centre to fit.
    func encode(_ source: MTLTexture, filterId: String, to target: MTLTexture, in commands: MTLCommandBuffer) {
        let pass = MTLRenderPassDescriptor()
        pass.colorAttachments[0].texture = target
        pass.colorAttachments[0].loadAction = .dontCare
        pass.colorAttachments[0].storeAction = .store
        guard let pipeline = pipelines[filterId] ?? pipelines[Filters.shared.default_.id],
              let encoder = commands.makeRenderCommandEncoder(descriptor: pass) else { return }
        var crop = Self.centreCrop(source: source, target: target)
        encoder.setRenderPipelineState(pipeline)
        encoder.setVertexBytes(&crop, length: MemoryLayout<SIMD4<Float>>.size, index: 0)
        encoder.setFragmentTexture(source, index: 0)
        encoder.drawPrimitives(type: .triangleStrip, vertexStart: 0, vertexCount: 4)
        encoder.endEncoding()
    }

    /// Draws offscreen and waits; returns BGRA rows, top row first.
    func renderToBytes(_ source: MTLTexture, filterId: String, width: Int, height: Int) -> Data? {
        let descriptor = MTLTextureDescriptor.texture2DDescriptor(
            pixelFormat: Self.pixelFormat, width: width, height: height, mipmapped: false)
        descriptor.usage = [.renderTarget, .shaderRead]
        descriptor.storageMode = .shared
        guard let target = device.makeTexture(descriptor: descriptor),
              let commands = queue.makeCommandBuffer() else { return nil }
        encode(source, filterId: filterId, to: target, in: commands)
        commands.commit()
        commands.waitUntilCompleted()
        guard commands.status == .completed else { return nil }
        var bytes = Data(count: width * height * 4)
        bytes.withUnsafeMutableBytes { buffer in
            target.getBytes(
                buffer.baseAddress!, bytesPerRow: width * 4,
                from: MTLRegionMake2D(0, 0, width, height), mipmapLevel: 0)
        }
        return bytes
    }

    /// The row and channel order the shared `CapturedFrame` uses.
    static func rgbaBottomUp(fromBgraTopDown bgra: Data, width: Int, height: Int) -> Data {
        let rowBytes = width * 4
        var rgba = Data(count: bgra.count)
        bgra.withUnsafeBytes { (source: UnsafeRawBufferPointer) in
            rgba.withUnsafeMutableBytes { (target: UnsafeMutableRawBufferPointer) in
                for row in 0..<height {
                    let from = row * rowBytes
                    let to = (height - 1 - row) * rowBytes
                    for pixel in stride(from: 0, to: rowBytes, by: 4) {
                        target[to + pixel] = source[from + pixel + 2]
                        target[to + pixel + 1] = source[from + pixel + 1]
                        target[to + pixel + 2] = source[from + pixel]
                        target[to + pixel + 3] = 255
                    }
                }
            }
        }
        return rgba
    }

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
