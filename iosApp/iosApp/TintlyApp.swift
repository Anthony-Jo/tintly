// [iOS 코드 읽는 순서]
// 1. TintlyApp.swift          앱 시작점 (Application + MainActivity)
// 2. MainViewController.kt    공통 Compose 화면을 iOS에 연결 (shared/src/iosMain)
// 3. IosCamera.kt             Kotlin이 정하고 Swift가 구현하는 인터페이스 (shared/src/iosMain)
// 4. AppGraphics.swift        그 인터페이스의 입구
// 5. CameraEngine.swift       카메라 → 화면, 촬영 (CameraX + GLSurfaceView)
// 6. FilterRenderer.swift     Metal로 필터 그리기 (OpenGL ES)
// 7. MetalPreviewView.swift   그림이 나오는 View
//
// [Kotlin과 다른 Swift 문법]
// let / var                    val / var
// guard let x = y else { … }   val x = y ?: return … (else 안에서 반드시 빠져나가야 한다)
// if let x { … }               x?.let { … }
// x!                           x!!
// defer { … }                  finally. 이 블록을 벗어날 때 실행된다
// do { try f() } catch { … }   try { f() } catch. 예외를 던지는 함수는 호출할 때 try를 붙여야 한다
// protocol / extension         interface / 확장 함수. extension에서는 인터페이스 구현도 추가할 수 있다
// func f(_ a: Int, to b: Int)  부를 때 f(1, to: 2). 이름이 둘이면 앞은 부르는 쪽, 뒤는 함수 안에서 쓴다. _는 이름 생략
// static / Self.f()            companion object의 멤버
// { x in … }, $0               { x -> … }, it
//
// [메모리 관리]
// Swift에는 가비지 컬렉터가 없다. 객체마다 참조 수를 세고 0이 되면 바로 해제한다(ARC).
// 두 객체가 서로를 잡으면 영영 해제되지 않으므로, 한쪽은 weak(WeakReference)로 잡는다.
import Shared
import SwiftUI

/// 앱의 시작점. `@main`이 붙은 타입에서 앱이 시작된다. Android의 `BaseApplication`(초기화)과
/// `MainActivity`(화면 띄우기)를 합친 역할이다. `struct`는 값 타입이고, `App`은 SwiftUI의 인터페이스다.
@main
struct TintlyApp: App {
    // Application.onCreate()에 해당한다. Swift로 만든 카메라·Metal 구현을 Kotlin에 넘기고 Koin을 시작한다.
    // Kotlin의 최상위 함수는 Swift에서 "파일이름Kt"의 함수로 보인다. 실제 이름은 initTintly인데,
    // Objective-C가 init으로 시작하는 이름을 생성자로 다루기 때문에 Kotlin 컴파일러가 앞에 do를 붙인다.
    init() {
        MainViewControllerKt.doInitTintly(graphics: AppGraphics())
    }

    // WindowGroup이 앱의 창이다. setContent { }처럼 그 안에 화면을 넣는다.
    // some Scene은 "Scene을 구현한 어떤 타입"이라는 뜻으로, 긴 실제 타입 이름을 적지 않게 해 준다.
    var body: some Scene {
        WindowGroup {
            ComposeView()
                // 노치와 홈 표시줄 영역까지 그린다. Android의 edge-to-edge와 같다.
                .ignoresSafeArea()
                .preferredColorScheme(.dark)
        }
    }
}

/// The whole UI is the shared Compose screen.
///
/// iOS의 화면 도구는 둘이다. SwiftUI는 Compose와 비슷한 선언형이고, UIKit은 View와 비슷한 예전 방식이다.
/// Compose 화면은 UIKit의 `UIViewController`로 나오므로, SwiftUI 안에 넣으려면 이 어댑터가 필요하다.
/// Compose에서 `AndroidView`로 기존 View를 넣는 것과 같다.
private struct ComposeView: UIViewControllerRepresentable {
    // AndroidView의 factory에 해당한다. 한 번만 불린다.
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    // AndroidView의 update에 해당한다. 상태는 Compose 쪽에서 관리하므로 할 일이 없다.
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
