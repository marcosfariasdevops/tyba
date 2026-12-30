package io.gitlab.marcosfariasdev.tyba.ios

import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.ios.lock.IosOsAuth
import io.gitlab.marcosfariasdev.tyba.ios.lock.SnapshotCover
import io.gitlab.marcosfariasdev.tyba.ios.player.IosPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ios.player.PlaybackSession
import io.gitlab.marcosfariasdev.tyba.ios.player.colourProofScreen
import io.gitlab.marcosfariasdev.tyba.ios.player.filtersProofScreen
import io.gitlab.marcosfariasdev.tyba.ios.player.floatingProofScreen
import io.gitlab.marcosfariasdev.tyba.ios.player.proofScreen
import io.gitlab.marcosfariasdev.tyba.ios.scan.CameraScanner
import io.gitlab.marcosfariasdev.tyba.ios.webview.IosWebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashEnvironment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.finished
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.watchPlayback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DarwinNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.startAppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.OffScreenSync
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerSignIns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.MetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.playingTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.App
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.appVersion
import io.gitlab.marcosfariasdev.tyba.sharedui.uiModule
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatform
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSProcessInfoPowerStateDidChangeNotification
import platform.Foundation.lowPowerModeEnabled
import platform.Network.nw_interface_type_other
import platform.Network.nw_path_get_status
import platform.Network.nw_path_is_expensive
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_monitor_t
import platform.Network.nw_path_status_satisfied
import platform.Network.nw_path_uses_interface_type
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIBackgroundTaskInvalid
import platform.UIKit.UIDevice
import platform.UIKit.UIViewController
import platform.darwin.dispatch_get_main_queue
import kotlin.concurrent.Volatile
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.setUnhandledExceptionHook

// why: chosen before the graph is built, since the extension proof counts what its clients do
private var network: NetworkEngine.Factory = DarwinNetworkEngine

// why: per process, so the graph is built once whatever iOS does with the view controller
private val started = lazy(::start)
private val lock: AppLock by started

/** Starts what the app does beside its screen, when iOS starts it for its downloads alone. */
internal fun startOffScreen() {
    started.value
    resumeTunnel(KoinPlatform.getKoin())
}

/** The app's one screen, for the Swift shell. */
@Suppress("FunctionName", "ktlint:standard:function-naming")
public fun MainViewController(): UIViewController {
    val appLock = lock
    val scanner = CameraScanner.orNull(links)
    val checks = systemChecks
    return ComposeUIViewController { App(lock = appLock, osAuth = IosOsAuth, pairLink = links.pair, qrScanner = scanner, watchLink = links.watch, systemChecks = checks) }
}

internal val links = AppLinks()

// why: made with the app's own screen, so that a proof is not asked about notifications
private val systemChecks by lazy { IosSystemChecks().also { MainScope().askToNotify(KoinPlatform.getKoin(), it::read) } }

/** What joins files, which [useRemuxer] sets. */
internal lateinit var appRemuxer: Remuxer
    private set

/** Gives the app [remuxer], for the Swift shell, before it asks for a screen. */
public fun useRemuxer(remuxer: Remuxer) {
    appRemuxer = remuxer
}

/** The WireGuard client, which [useWireGuard] sets. */
internal lateinit var appWireGuard: WireGuardClient
    private set

/** Gives the app [client], for the Swift shell, before it asks for a screen. */
public fun useWireGuard(client: WireGuardClient) {
    appWireGuard = client
}

/** The translation library, which [useTinyTranslate] sets. */
internal lateinit var appTinyTranslate: TinyTranslateClient
    private set

/** Gives the app [client], for the Swift shell, before it asks for a screen. */
public fun useTinyTranslate(client: TinyTranslateClient) {
    appTinyTranslate = client
}

/** The speech recognition library, which [useTinyAsr] sets. */
internal lateinit var appTinyAsr: TinyAsrClient
    private set

/** Gives the app [client], for the Swift shell, before it asks for a screen. */
public fun useTinyAsr(client: TinyAsrClient) {
    appTinyAsr = client
}

/** A `tyba://` link that another app or the system's camera opened, for the Swift shell. */
public fun openLink(link: String): Unit = links.open(link, scanned = false)

/** A screen that only plays [url], for a debug build's proof that the player works (`TybaApp.swift`). */
// why: it takes the graph from the lock's start, as the app does, so the proof plays through the app's own network
@Suppress("FunctionName", "ktlint:standard:function-naming")
public fun PlayerProofViewController(url: String): UIViewController = lock.let { proofScreen(KoinPlatform.getKoin().get(), url) }

/** The same for [url], a sound, with Skip silence and Normalize volume on. */
@Suppress("FunctionName", "ktlint:standard:function-naming")
public fun FiltersProofViewController(url: String): UIViewController = lock.let { filtersProofScreen(KoinPlatform.getKoin().get(), url) }

/** The same for the clip at [url], with and without the colour correction for media. */
@Suppress("FunctionName", "ktlint:standard:function-naming")
public fun ColourProofViewController(url: String): UIViewController = lock.let { colourProofScreen(KoinPlatform.getKoin().get(), url) }

/** The same for the clip at [url], with a picture-in-picture window when the app leaves the screen. */
@Suppress("FunctionName", "ktlint:standard:function-naming")
public fun FloatingProofViewController(url: String): UIViewController = lock.let { floatingProofScreen(KoinPlatform.getKoin().get(), url) }

/**
 * Installs the first of [ids] (separated by commas) that answers a search, and asks for each address of [refused], for a debug build's proof
 * that extensions work and stay off the local network (`TybaApp.swift`).
 */
@Suppress("FunctionName", "ktlint:standard:function-naming")
public fun ExtensionProofViewController(ids: String, refused: String): UIViewController {
    val traffic = ProofTraffic()
    network = DarwinNetworkEngine.watchedBy(traffic)
    return lock.let { extensionProofScreen(KoinPlatform.getKoin(), traffic, ids.split(','), refused.split(',')) }
}

/** Proves device sync against the ports [silent] and [java] of this machine, for a debug build (`TybaApp.swift`). */
@Suppress("FunctionName", "ktlint:standard:function-naming")
public fun SyncProofViewController(silent: String, java: String): UIViewController = lock.let { syncProofScreen(KoinPlatform.getKoin(), SyncProofPeers(silent.toInt(), java.toInt())) }

/** Proves what protects the user's data and accounts, for a debug build (`TybaApp.swift`). */
@Suppress("FunctionName", "ktlint:standard:function-naming")
public fun AccountsProofViewController(): UIViewController = lock.let { accountsProofScreen(KoinPlatform.getKoin()) }

/** Downloads what comes in more than one file: [video] with [audio], and the playlists of the server at [server], for a debug build (`TybaApp.swift`). */
@Suppress("FunctionName", "ktlint:standard:function-naming")
public fun DownloadsProofViewController(video: String, audio: String, server: String): UIViewController = lock.let { downloadsProofScreen(KoinPlatform.getKoin(), DownloadsProofMedia(video, audio, server)) }

/** Proves the WireGuard tunnel with the server that [config], a file, leads to, for a debug build (`TybaApp.swift`). */
@Suppress("FunctionName", "ktlint:standard:function-naming")
public fun TunnelProofViewController(config: String, inside: String, outside: String): UIViewController = lock.let { tunnelProofScreen(KoinPlatform.getKoin(), TunnelProofServers(config, inside, outside)) }

@Volatile private var knownVersion = "unknown"

/** Starts the app's graph and what runs beside the screen, as the desktop's `main` does; returns the app lock. */
private fun start(): AppLock {
    val scope = MainScope()
    val version = scope.async { appVersion().also { knownVersion = it } }
    val device = UIDevice.currentDevice
    reportUncaught(CrashReports.open(dataDir()) { CrashEnvironment(knownVersion, "${device.systemName} ${device.systemVersion}", device.model) })
    val koin = startKoin { modules(listOf(iosModule(scope, network) { version.await() }) + sharedLogicModules + uiModule) }.koin
    koin.get<DeviceState>().webView = IosWebViewBackend
    val syncHost = koin.get<SyncHost>()
    followNetwork(koin.get(), syncHost)
    followBattery(koin.get())
    // why: the stored proxy and resolver apply before the first request (each request waits for them)
    startAppNetwork(koin.get(), koin.get(), koin.get())
    val clock = koin.get<() -> Long>(Clock)
    val controller = koin.get<PlayerController>()
    Diagnostics.watchPlayback(controller.nowPlaying, scope)
    koin.get<DownloadManager>().apply {
        // why: device sync opens with the screen, and [OffScreenSync] says when
        start(relayed = false)
        watchPlayback(controller, scope, clock)
    }
    val appLock = AppLock.following(koin.get(), clock, scope, koin.get())
    val cover = SnapshotCover(scope)
    val player = koin.get<IosPlayerPlatform>()
    val titles = koin.get<MetadataTranslator>().playingTitle(controller.nowPlaying, koin.get<ContentGatekeeper>().contentGate())
    PlaybackSession(controller, player, scope, koin.get(), titles) { resumeTunnel(koin) }.start(koin.get(), koin.get())
    // why: iOS may start the app, and even ask for its screen, for its downloads alone
    syncHost.onScreen.value = UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateBackground
    if (!syncHost.onScreen.value) player.away()
    onEvery(UIApplicationDidEnterBackgroundNotification) {
        player.away()
        appLock.away()
        if (appLock.enabled.value) cover.show()
        syncHost.onScreen.value = false
    }
    onEvery(UIApplicationWillEnterForegroundNotification) {
        resumeTunnel(koin)
        player.back()
        appLock.back()
        cover.lift()
        syncHost.onScreen.value = true
    }
    // why: a start off the screen may be followed by the first screen with no return from the background
    onEvery(UIApplicationDidBecomeActiveNotification) {
        if (!syncHost.onScreen.value) {
            resumeTunnel(koin)
            player.back()
        }
        syncHost.onScreen.value = true
    }
    val needed = combine(syncHost.onScreen, controller.engine.state) { onScreen, state -> onScreen || state.playing }
    offScreenSync = OffScreenSync(syncHost, koin.get(), koin.get(), koin.get<DownloadManager>())
    scope.launch { offScreenSync.run(needed) { stayAwake("sync") } }
    scope.keepDownloading(koin, needed)
    scope.launch { syncHost.onScreen.collectLatest { shown -> if (!shown) koin.get<DownloadManager>().downloads().finished().collect { notifyDownloaded(it, koin.get()) } } }
    koin.get<DeviceState>().onNewUploads = { if (!syncHost.onScreen.value) notifyUploads(it) }
    scope.keepRefreshing(koin.get())
    // why: a tracker's sign-in window lies over the lock screen, and unlike an extension's it does not end with the page that opened it
    scope.launch { koin.get<TrackerSignIns>().endWhenLocked(appLock.state) }
    scope.openTapped(koin, syncHost, appLock)
    return appLock
}

/** Asks iOS to let the app run on off the screen, for about 30 s, until the returned function is called. */
internal fun stayAwake(task: String): () -> Unit {
    val app = UIApplication.sharedApplication
    var id = UIBackgroundTaskInvalid
    fun end() {
        if (id != UIBackgroundTaskInvalid) app.endBackgroundTask(id)
        id = UIBackgroundTaskInvalid
    }
    // why: iOS ends the app when its time is over and the task is not
    id = app.beginBackgroundTaskWithName(task, ::end)
    return ::end
}

/** Whether iOS has said what the network is. */
internal val networkKnown = MutableStateFlow(false)

/** Closes and opens device sync off the screen; made with the app's graph. */
internal lateinit var offScreenSync: OffScreenSync
    private set

private val pathMonitor: nw_path_monitor_t = nw_path_monitor_create()

/**
 * Keeps [DeviceState.metered] and [SyncHost.network] as iOS sees the network: mobile data and a personal hotspot are metered, and carry no other device's
 * traffic (ADR 0007). The Wi-Fi's name takes an entitlement and the location, so it stays unknown.
 */
private fun followNetwork(device: DeviceState, syncHost: SyncHost) {
    // why: until iOS answers, a guess must not spend mobile data
    device.metered.value = true
    syncHost.relayAllowed.value = false
    syncHost.network.value = SyncNetwork(unmetered = false, powerSave = NSProcessInfo.processInfo.lowPowerModeEnabled)
    nw_path_monitor_set_queue(pathMonitor, dispatch_get_main_queue())
    nw_path_monitor_set_update_handler(pathMonitor) { path ->
        val metered = nw_path_is_expensive(path)
        device.metered.value = metered
        syncHost.relayAllowed.value = !metered
        syncHost.network.update {
            it.copy(
                connected = nw_path_get_status(path) == nw_path_status_satisfied,
                unmetered = !metered,
                // why: a VPN's interface is of no known kind
                vpn = nw_path_uses_interface_type(path, nw_interface_type_other),
            )
        }
        networkKnown.value = true
    }
    nw_path_monitor_start(pathMonitor)
    onEvery(NSProcessInfoPowerStateDidChangeNotification) { syncHost.network.update { it.copy(powerSave = NSProcessInfo.processInfo.lowPowerModeEnabled) } }
}

internal fun onEvery(notification: String?, block: (NSNotification) -> Unit) {
    NSNotificationCenter.defaultCenter.addObserverForName(notification, null, NSOperationQueue.mainQueue) { it?.let(block) }
}

// why: the hook keeps a failed coroutine from ending the app, and what it recorded is offered at the next start, as on the other platforms;
// ios.yml fails on the line it prints, since an error in a composition's coroutine stops the screen
@OptIn(ExperimentalNativeApi::class)
private fun reportUncaught(crashes: CrashStore) {
    setUnhandledExceptionHook { e ->
        println("tyba: uncaught ${e.stackTraceToString()}")
        crashes.record("ios", e)
    }
}
