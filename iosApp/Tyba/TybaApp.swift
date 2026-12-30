import SwiftUI
import TybaKit

/// The Swift shell: one window that holds the shared Compose UI (`MainViewController` in `src/iosMain`).
@main
struct TybaApp: App {
    @UIApplicationDelegateAdaptor private var delegate: TybaDelegate

    init() {
        MainViewControllerKt.useRemuxer(remuxer: FFmpegRemuxer())
        MainViewControllerKt.useWireGuard(client: LinkedWireGuard())
        MainViewControllerKt.useTinyTranslate(client: LinkedTinyTranslate())
        MainViewControllerKt.useTinyAsr(client: LinkedTinyAsr())
        // why: iOS takes this only until the app has started
        BackgroundKt.registerBackgroundWork()
    }

    var body: some Scene {
        WindowGroup {
            // why: Compose lays out around the notch, the home indicator and the keyboard by itself
            ComposeScreen().ignoresSafeArea()
                .onOpenURL { url in MainViewControllerKt.openLink(link: url.absoluteString) }
        }
    }
}

/// What iOS says to an app's delegate alone.
private final class TybaDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, handleEventsForBackgroundURLSession identifier: String, completionHandler: @escaping () -> Void) {
        BackgroundKt.transfersEnded(done: completionHandler)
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
        // why: and for the audio filters: -proof-filters <file with a silence>
        if let flag = arguments.firstIndex(of: "-proof-filters"), flag + 1 < arguments.count {
            return MainViewControllerKt.FiltersProofViewController(url: arguments[flag + 1])
        }
        // why: and for the colour correction of the video: -proof-colour <file with a coloured picture>
        if let flag = arguments.firstIndex(of: "-proof-colour"), flag + 1 < arguments.count {
            return MainViewControllerKt.ColourProofViewController(url: arguments[flag + 1])
        }
        // why: and for picture-in-picture: -proof-floating <file with a video>
        if let flag = arguments.firstIndex(of: "-proof-floating"), flag + 1 < arguments.count {
            return MainViewControllerKt.FloatingProofViewController(url: arguments[flag + 1])
        }
        // why: the same for a source: -proof-extension <ids> -proof-refused <addresses>, each list separated by commas
        if let flag = arguments.firstIndex(of: "-proof-extension"), flag + 3 < arguments.count, arguments[flag + 2] == "-proof-refused" {
            return MainViewControllerKt.ExtensionProofViewController(ids: arguments[flag + 1], refused: arguments[flag + 3])
        }
        // why: and for device sync: -proof-sync <port that says nothing> <port of Java's TLS>
        if let flag = arguments.firstIndex(of: "-proof-sync"), flag + 2 < arguments.count {
            return MainViewControllerKt.SyncProofViewController(silent: arguments[flag + 1], java: arguments[flag + 2])
        }
        // why: and for what protects the user's data and accounts: -proof-accounts
        if arguments.contains("-proof-accounts") {
            return MainViewControllerKt.AccountsProofViewController()
        }
        // why: and for downloads: -proof-downloads <file with a video> <file with its audio> <address of their playlists>
        if let flag = arguments.firstIndex(of: "-proof-downloads"), flag + 3 < arguments.count {
            return MainViewControllerKt.DownloadsProofViewController(video: arguments[flag + 1], audio: arguments[flag + 2], server: arguments[flag + 3])
        }
        // why: and for the WireGuard tunnel: -proof-tunnel <config file> <address inside the tunnel> <the same server's address outside>
        if let flag = arguments.firstIndex(of: "-proof-tunnel"), flag + 3 < arguments.count {
            return MainViewControllerKt.TunnelProofViewController(config: arguments[flag + 1], inside: arguments[flag + 2], outside: arguments[flag + 3])
        }
        #endif
        return MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
