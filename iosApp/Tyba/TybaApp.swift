import AVKit
import SwiftUI
import TybaKit

/// The Swift shell: one window that holds the shared Compose UI (`MainViewController` in `src/iosMain`).
@main
struct TybaApp: App {
    @UIApplicationDelegateAdaptor private var delegate: TybaDelegate

    init() {
        MainViewControllerKt.useRemuxer(remuxer: FFmpegRemuxer())
        MainViewControllerKt.useWireGuard(client: LinkedWireGuard())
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
        if arguments.contains("-proof-buffers") {
            return BuffersScreen()
        }
        if let flag = arguments.firstIndex(of: "-proof-control"), flag + 1 < arguments.count {
            return ControlScreen(url: URL(fileURLWithPath: arguments[flag + 1]))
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

#if DEBUG && targetEnvironment(simulator)
/// Apple's own player in a picture-in-picture window, to compare with (trial only).
private final class ControlScreen: UIViewController, AVPictureInPictureControllerDelegate {
    private let player: AVQueuePlayer
    private let looper: AVPlayerLooper
    private var window: AVPictureInPictureController?
    private var picture: AVPlayerLayer?

    init(url: URL) {
        player = AVQueuePlayer()
        looper = AVPlayerLooper(player: player, templateItem: AVPlayerItem(url: url))
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { nil }

    override func viewDidLoad() {
        super.viewDidLoad()
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        try? AVAudioSession.sharedInstance().setActive(true)
        let layer = AVPlayerLayer(player: player)
        view.layer.addSublayer(layer)
        picture = layer
        window = AVPictureInPictureController(playerLayer: layer)
        window?.delegate = self
        window?.canStartPictureInPictureAutomaticallyFromInline = true
        player.play()
        Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            guard let self else { return }
            fputs("control: time=\(self.player.currentTime().seconds) ready=\(layer.isReadyForDisplay) possible=\(self.window?.isPictureInPicturePossible ?? false) open=\(self.window?.isPictureInPictureActive ?? false)\n", stderr)
        }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        picture?.frame = view.bounds
    }
}
#endif

#if DEBUG && targetEnvironment(simulator)
/// Plain orange sample buffers in a picture-in-picture window, to compare with (trial only).
private final class BuffersScreen: UIViewController, AVPictureInPictureControllerDelegate, AVPictureInPictureSampleBufferPlaybackDelegate {
    private let layer = AVSampleBufferDisplayLayer()
    private var window: AVPictureInPictureController?
    private var pool: CVPixelBufferPool?
    private var made = 0

    override func viewDidLoad() {
        super.viewDidLoad()
        try? AVAudioSession.sharedInstance().setCategory(.playback)
        try? AVAudioSession.sharedInstance().setActive(true)
        let attributes: [CFString: Any] = [kCVPixelBufferPixelFormatTypeKey: kCVPixelFormatType_32BGRA, kCVPixelBufferWidthKey: 320, kCVPixelBufferHeightKey: 240, kCVPixelBufferIOSurfacePropertiesKey: [:] as CFDictionary]
        CVPixelBufferPoolCreate(nil, nil, attributes as CFDictionary, &pool)
        view.layer.addSublayer(layer)
        let source = AVPictureInPictureController.ContentSource(sampleBufferDisplayLayer: layer, playbackDelegate: self)
        window = AVPictureInPictureController(contentSource: source)
        window?.delegate = self
        window?.canStartPictureInPictureAutomaticallyFromInline = true
        Timer.scheduledTimer(withTimeInterval: 0.04, repeats: true) { [weak self] _ in self?.send() }
    }

    private func send() {
        var buffer: CVPixelBuffer?
        guard let pool, CVPixelBufferPoolCreatePixelBuffer(nil, pool, &buffer) == kCVReturnSuccess, let buffer else { return }
        CVPixelBufferLockBaseAddress(buffer, [])
        let base = CVPixelBufferGetBaseAddress(buffer)!.assumingMemoryBound(to: UInt8.self)
        let bytes = CVPixelBufferGetBytesPerRow(buffer)
        for y in 0..<240 { for x in 0..<320 { let at = y * bytes + x * 4; base[at] = 0; base[at + 1] = 180; base[at + 2] = 255; base[at + 3] = 255 } }
        CVPixelBufferUnlockBaseAddress(buffer, [])
        var format: CMVideoFormatDescription?
        CMVideoFormatDescriptionCreateForImageBuffer(allocator: nil, imageBuffer: buffer, formatDescriptionOut: &format)
        var timing = CMSampleTimingInfo(duration: .invalid, presentationTimeStamp: CMClockGetTime(CMClockGetHostTimeClock()), decodeTimeStamp: .invalid)
        var sample: CMSampleBuffer?
        CMSampleBufferCreateReadyWithImageBuffer(allocator: nil, imageBuffer: buffer, formatDescription: format!, sampleTiming: &timing, sampleBufferOut: &sample)
        guard let sample else { return }
        let attachments = CMSampleBufferGetSampleAttachmentsArray(sample, createIfNecessary: true)!
        let first = unsafeBitCast(CFArrayGetValueAtIndex(attachments, 0), to: CFMutableDictionary.self)
        CFDictionarySetValue(first, Unmanaged.passUnretained(kCMSampleAttachmentKey_DisplayImmediately).toOpaque(), Unmanaged.passUnretained(kCFBooleanTrue).toOpaque())
        layer.enqueue(sample)
        made += 1
        if made % 50 == 0 { fputs("control: buffers=\(made) possible=\(window?.isPictureInPicturePossible ?? false) open=\(window?.isPictureInPictureActive ?? false) status=\(layer.status.rawValue)\n", stderr) }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        layer.frame = view.bounds
    }

    func pictureInPictureController(_ controller: AVPictureInPictureController, setPlaying playing: Bool) {}
    func pictureInPictureControllerTimeRangeForPlayback(_ controller: AVPictureInPictureController) -> CMTimeRange { CMTimeRange(start: .negativeInfinity, duration: .positiveInfinity) }
    func pictureInPictureControllerIsPlaybackPaused(_ controller: AVPictureInPictureController) -> Bool { false }
    func pictureInPictureController(_ controller: AVPictureInPictureController, didTransitionToRenderSize size: CMVideoDimensions) {}
    func pictureInPictureController(_ controller: AVPictureInPictureController, skipByInterval interval: CMTime, completion: @escaping () -> Void) { completion() }
}
#endif
