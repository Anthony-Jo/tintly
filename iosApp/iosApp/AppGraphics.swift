import Metal
import Shared
import UIKit

/// Gives the shared Kotlin code its iOS camera and Metal renderer.
///
/// Kotlin 인터페이스 `IosGraphics`(shared/src/iosMain)를 Swift로 구현한 클래스다. `import Shared`의 Shared가
/// Gradle의 `:shared` 모듈로 만든 프레임워크이고, 그 안의 Kotlin 타입을 Swift 타입처럼 쓴다.
/// Kotlin 클래스는 기본이 final이지만 Swift 클래스는 상속이 열려 있어, 막으려면 `final`을 붙인다.
final class AppGraphics: IosGraphics {
    /// Compiled once and shared by the preview and the filter buttons.
    ///
    /// Kotlin의 `by lazy`와 비슷하지만 여러 스레드에서 동시에 불러도 안전하지는 않다. 그래서 아래 `lock`을 쓴다.
    /// `{ … }()`는 람다를 만들자마자 실행해 그 결과를 값으로 쓰는 표현이다.
    private lazy var renderer: FilterRenderer? = {
        do {
            return try FilterRenderer()
        } catch {
            // NSLog는 Log.i에 해당하고, \(error)는 문자열 템플릿 ${error}이다. catch 안에서 error는 저절로 생긴다.
            NSLog("Tintly: Metal renderer unavailable: \(error)")
            return nil
        }
    }()
    private let lock = NSLock()

    /// 식이 하나뿐인 함수는 `return`을 생략할 수 있다. 객체를 만들 때 `new`가 없는 것은 Kotlin과 같다.
    func createCamera(listener: IosCameraListener) -> IosCameraEngine {
        CameraEngine(renderer: sharedRenderer(), listener: listener)
    }

    /// Decodes the photo once and draws every filter from the same texture.
    /// `Data`는 ByteArray에 해당하고 Kotlin 쪽에서는 `NSData`로 보인다. Kotlin의 Int는 32비트라 `Int32`가 된다.
    func renderSquares(photo: Data, filterIds: [String], sizePx: Int32) -> [Data]? {
        guard let renderer = sharedRenderer(),
              let image = UIImage(data: photo)?.cgImage,
              let source = renderer.makeTexture(from: image) else { return nil }
        // compactMap은 mapNotNull이다. 하나라도 실패하면 개수가 달라지므로 아래에서 nil을 돌려준다.
        let squares = filterIds.compactMap {
            renderer.renderToBytes(source, filterId: $0, width: Int(sizePx), height: Int(sizePx))
        }
        return squares.count == filterIds.count ? squares : nil
    }

    /// The buttons ask from a background thread while the preview is being created on the main one.
    private func sharedRenderer() -> FilterRenderer? {
        // synchronized(lock) { … }과 같다. defer가 함수를 빠져나갈 때 잠금을 푼다.
        lock.lock()
        defer { lock.unlock() }
        return renderer
    }
}
