import Metal
import QuartzCore
import UIKit

/// A view backed by a CAMetalLayer. Frames are drawn from the camera queue.
final class MetalPreviewView: UIView {
    override class var layerClass: AnyClass { CAMetalLayer.self }

    var metalLayer: CAMetalLayer { layer as! CAMetalLayer }

    init(device: MTLDevice?) {
        super.init(frame: .zero)
        backgroundColor = .black
        isUserInteractionEnabled = false
        metalLayer.device = device
        metalLayer.pixelFormat = FilterRenderer.pixelFormat
        metalLayer.framebufferOnly = true
        metalLayer.colorspace = CGColorSpace(name: CGColorSpace.sRGB)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("not used") }

    override func layoutSubviews() {
        super.layoutSubviews()
        let scale = window?.screen.nativeScale ?? traitCollection.displayScale
        metalLayer.contentsScale = scale
        metalLayer.drawableSize = CGSize(width: bounds.width * scale, height: bounds.height * scale)
    }
}
