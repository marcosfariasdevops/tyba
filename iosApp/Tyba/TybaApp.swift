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
        #if DEBUG && targetEnvironment(simulator)
        // why: ios.yml proves the player with a clip it names at launch (-proof <address>); an app for a phone has no such argument
        let arguments = CommandLine.arguments
        if let flag = arguments.firstIndex(of: "-proof"), flag + 1 < arguments.count {
            return MainViewControllerKt.PlayerProofViewController(url: arguments[flag + 1])
        }
        #endif
        return MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
