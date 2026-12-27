import Metal
import QuartzCore
import UIKit

/// A view backed by a CAMetalLayer. Frames are drawn from the camera queue.
///
/// `GLSurfaceView`에 해당하지만 View만 있고 그리기 스레드는 없다. 언제 그릴지는 `CameraEngine`이 정한다.
/// iOS의 모든 `UIView`는 실제 그림을 담는 레이어(CALayer)를 하나씩 갖는다. `CAMetalLayer`는 그중
/// Metal로 직접 그릴 수 있는 레이어로, SurfaceView의 Surface와 비슷하다.
final class MetalPreviewView: UIView {
    // 이 View가 기본 레이어 대신 CAMetalLayer를 쓰게 한다. class var는 재정의할 수 있는 static 속성이다.
    override class var layerClass: AnyClass { CAMetalLayer.self }

    // 값을 저장하지 않는 속성으로 Kotlin의 get()과 같다. as!는 실패하면 앱이 죽는 형 변환(as)이고,
    // 위에서 레이어 종류를 정했으므로 여기서는 항상 성공한다.
    var metalLayer: CAMetalLayer { layer as! CAMetalLayer }

    init(device: MTLDevice?) {
        super.init(frame: .zero)
        backgroundColor = .black
        // 터치를 받지 않는다. 버튼은 위에 겹친 Compose 화면이 처리한다.
        isUserInteractionEnabled = false
        metalLayer.device = device
        metalLayer.pixelFormat = FilterRenderer.pixelFormat
        // 화면에 내보내기만 하고 다시 읽지 않는다고 알려 시스템이 최적화할 수 있게 한다.
        // 그래서 촬영할 때는 화면을 읽지 않고 따로 한 번 더 그린다(CameraEngine.takePhoto).
        metalLayer.framebufferOnly = true
        metalLayer.colorspace = CGColorSpace(name: CGColorSpace.sRGB)
    }

    // 화면을 XML(iOS는 storyboard)로 만들 때 쓰는 생성자다. UIView를 상속하면 반드시 적어야 하지만
    // 이 앱은 쓰지 않으므로 부를 수 없게 막아 둔다.
    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("not used") }

    /// 크기가 정해지거나 바뀔 때 불린다. `onSizeChanged`에 해당한다.
    override func layoutSubviews() {
        super.layoutSubviews()
        // iOS의 크기 단위 포인트(pt)는 dp에, scale은 density에 해당한다. ??는 ?:이다.
        // 실제로 그릴 픽셀 크기(drawableSize)는 pt에 scale을 곱해 직접 정해 줘야 한다.
        let scale = window?.screen.nativeScale ?? traitCollection.displayScale
        metalLayer.contentsScale = scale
        metalLayer.drawableSize = CGSize(width: bounds.width * scale, height: bounds.height * scale)
    }
}
