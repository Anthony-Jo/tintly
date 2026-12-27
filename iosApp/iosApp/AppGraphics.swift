import Metal
import Shared
import UIKit

/// Gives the shared Kotlin code its iOS camera and Metal renderer.
final class AppGraphics: IosGraphics {
    /// Compiled once and shared by the preview and the filter buttons.
    private lazy var renderer: FilterRenderer? = {
        do {
            return try FilterRenderer()
        } catch {
            NSLog("Tintly: Metal renderer unavailable: \(error)")
            return nil
        }
    }()
    private let lock = NSLock()

    func createCamera(listener: IosCameraListener) -> IosCameraEngine {
        CameraEngine(renderer: sharedRenderer(), listener: listener)
    }

    /// Decodes the photo once and draws every filter from the same texture.
    func renderSquares(photo: Data, filterIds: [String], sizePx: Int32) -> [Data]? {
        guard let renderer = sharedRenderer(),
              let image = UIImage(data: photo)?.cgImage,
              let source = renderer.makeTexture(from: image) else { return nil }
        let squares = filterIds.compactMap {
            renderer.renderToBytes(source, filterId: $0, width: Int(sizePx), height: Int(sizePx))
        }
        return squares.count == filterIds.count ? squares : nil
    }

    /// The buttons ask from a background thread while the preview is being created on the main one.
    private func sharedRenderer() -> FilterRenderer? {
        lock.lock()
        defer { lock.unlock() }
        return renderer
    }
}
