import Shared
import SwiftUI

@main
struct TintlyApp: App {
    init() {
        MainViewControllerKt.doInitTintly(graphics: AppGraphics())
    }

    var body: some Scene {
        WindowGroup {
            ComposeView()
                .ignoresSafeArea()
                .preferredColorScheme(.dark)
        }
    }
}

/// The whole UI is the shared Compose screen.
private struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
