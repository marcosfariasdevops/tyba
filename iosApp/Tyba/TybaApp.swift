import SwiftUI
import TybaKit

/// The Swift shell: one window that holds the shared Compose UI (`MainViewController` in `src/iosMain`).
@main
struct TybaApp: App {
    var body: some Scene {
        WindowGroup {
            // why: Compose lays out around the notch, the home indicator and the keyboard by itself
            ComposeScreen().ignoresSafeArea()
        }
    }
}

private struct ComposeScreen: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
