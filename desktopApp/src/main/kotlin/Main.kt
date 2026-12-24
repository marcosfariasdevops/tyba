package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.TrayState
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.gitlab.marcosfariasdev.tyba.desktop.player.DesktopPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.desktop.tray.SniTray
import io.gitlab.marcosfariasdev.tyba.desktop.tray.TrayActions
import io.gitlab.marcosfariasdev.tyba.desktop.tray.trayMenu
import io.gitlab.marcosfariasdev.tyba.desktop.tray.trayPixmaps
import io.gitlab.marcosfariasdev.tyba.desktop.webview.DesktopWebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopCacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashEnvironment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.watchPlayback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.startAppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.AppStartup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.gitlab.marcosfariasdev.tyba.sharedui.App
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DevicesRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.trayDevices
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.appVersion
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.inTrayNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.outOfMemoryNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.trayTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.uiModule
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path
import okio.Path.Companion.toOkioPath
import org.jetbrains.compose.resources.decodeToSvgPainter
import org.koin.core.context.startKoin
import java.awt.SystemTray
import java.io.File
import java.util.concurrent.atomic.AtomicReference

internal val TrayAnnouncedPref = boolPref("${DEVICE_PREFIX}desktop.trayAnnounced", PrefScope.DEVICE, false)

private const val WATCH_QUIT_WAIT_MILLIS = 2_000L

// why: quitting must not hang or fail on a session goodbye; peers notice a dropped connection anyway
private suspend fun WatchTogether.endWatchForQuit(expected: ActiveWatch? = null) {
    withTimeoutOrNull(WATCH_QUIT_WAIT_MILLIS) {
        // why: the timeout cancels this block, so withTimeoutOrNull ends the wait whatever the block caught; the goodbye's own failure, an Error included, is dropped so the quit goes on
        runCatchingContained { if (expected == null) end() else end(expected) }
    }
}

// why: the launcher (packaging/flatpak/tyba.sh) hands the JVM its options in JAVA_TOOL_OPTIONS, and without the Flatpak's sandbox a browser the
// app opens would pass them on: a Java older than 24 stops at the AOT ones
private fun forgetLauncherOptions() {
    if (System.getenv("APPIMAGE") != null) com.sun.jna.NativeLibrary.getInstance("c").getFunction("unsetenv").invokeInt(arrayOf<Any>("JAVA_TOOL_OPTIONS"))
}

fun main(args: Array<String>) {
    forgetLauncherOptions()
    val dataDir = try {
        migrateDesktopData()
    } catch (e: DataDirLockedException) {
        // why: opening a library while another start may still move or delete the old one could lose data
        javax.swing.JOptionPane.showMessageDialog(null, e.message, "Tyba", javax.swing.JOptionPane.ERROR_MESSAGE)
        kotlin.system.exitProcess(1)
    }
    prepareDataDir(dataDir)
    // why: docs/torrents.md, the desktop starts the app again for each link or file it opens, and two apps on one library is not what the user asked for
    if (args.isNotEmpty() && OpenRequests.handOver(dataDir, args.map(::wholePath))) return
    val beside = OpenRequests.isOpen(dataDir)
    val scope = MainScope()
    val appVersion = AtomicReference("unknown")
    // why: read in the background, so the start never waits on it; crash reports say "unknown" until it is read, and a peer's greeting waits for it
    val version = scope.async { appVersion().also(appVersion::set) }
    val crashes = CrashReports.open(dataDir.toOkioPath()) {
        CrashEnvironment(appVersion.get(), "${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})", "desktop, JVM ${System.getProperty("java.version")}")
    }
    installCrashLog(crashes, scope) { outOfMemoryNotice(crashes.directory.toString()) }
    openDiagnostics(dataDir, appVersion::get, scope)
    var windowState: WindowState? = null
    // why: ADR 0002, the graph is built by Koin from the platform module and the shared ones; main only starts what needs starting
    val koin = startKoin { modules(listOf(desktopModule(scope, { version.await() }, torrents = { torrentDir(desktopCacheDir(), beside) }) { windowState }) + sharedLogicModules + uiModule) }.koin
    val ioDispatcher = koin.get<CoroutineDispatcher>(IoDispatcher)
    // why: a move records the old and new roots in the new data dir; rewrite the stored download paths before DownloadManager.start() checks them
    runBlocking(ioDispatcher) { remapMovedDownloads(koin.get<TybaDatabase>(), dataDir) }
    val device = koin.get<DeviceState>()
    // why: the stored proxy, resolver and tunnel apply before the first request (each request waits for them), and the WebView before an extension asks for one
    startAppNetwork(koin.get(), koin.get(), koin.get())
    device.webView = DesktopWebViewBackend(koin.get<Path>(CacheDir).toFile())
    val prefs = koin.get<PrefStore>()
    val clock = koin.get<() -> Long>(Clock)
    val watch = koin.get<WatchTogether>()
    val feed = koin.get<FeedRepository>()
    val deviceSync = koin.get<SyncService>()
    // why: a process exit can bypass Compose's window and tray quit actions; the JVM halts once its shutdown hooks return, so this hook's thread
    // blocks on the goodbye, for at most WATCH_QUIT_WAIT_MILLIS
    Runtime.getRuntime().addShutdownHook(Thread({ runBlocking { watch.endWatchForQuit() } }, "tyba-watch-shutdown"))
    trackMetered(device, scope)
    val platform = koin.get<DesktopPlayerPlatform>()
    val controller = koin.get<PlayerController>()
    Diagnostics.watchPlayback(controller.nowPlaying, scope)
    // why: in-process queue while the app is open; unfinished rows resume at the next launch (grill §8)
    koin.get<DownloadManager>().apply {
        // why: scripts/dev/hot.sh runs the app on a seeded library; the start-up refresh and the download queue would rewrite its rows and reach the network
        if (fixtureRun) koin.get<AppStartup>().skip() else start()
        watchPlayback(controller, scope, clock)
    }
    val player = koin.get<PlayerUi>()
    inhibitWhilePlaying(controller, prefs, device, scope)
    // why: no OS prompt yet behind OsAuth on the desktop, so the lock needs the app's own PIN or password (ADR 0012)
    val lock = AppLock.following(prefs, clock, scope, needsSecret = true)
    // why: escape hatch for window managers where the app-drawn frame misbehaves
    val decorated = System.getenv("TYBA_DECORATED") == "1"
    // why: AWT's tray is XEmbed, which KDE bridges with a white fringe; a StatusNotifierWatcher on the bus takes a native item instead (docs/ui.md)
    val nativeTray = SniTray.watcherPresent()
    val awtTray = runCatching { SystemTray.isSupported() }.getOrDefault(false)
    val visibility = WindowVisibility(
        nativeTray,
        awtTray,
        prefs.pref(CloseMinimizesPref).stateIn(scope, SharingStarted.Eagerly, false),
        announced = { prefs.prefValue(TrayAnnouncedPref) },
        markAnnounced = { prefs.set(TrayAnnouncedPref, true) },
        notice = { inTrayNotice() },
    )
    val iconSvg = checkNotNull(object {}.javaClass.getResourceAsStream("/tyba.svg")).use { it.readBytes() }
    val trayIcon by lazy { trayPixmaps(iconSvg) }
    val tray = TrayState()
    val feedRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val devicesRequests = MutableSharedFlow<DevicesRequest>(extraBufferCapacity = 1)
    // why: a click on a notification brings the window up from the tray or behind others, then opens the item, or the Feed for a summary
    watchUploads(prefs, feed, device, scope, tray, { visibility.looking }) { items ->
        scope.launch {
            visibility.raise()
            // why: ADR 0012, an item opened from outside waits for the unlock and is dropped if the app goes away again
            lock.whenOpen {
                if (items.size == 1) scope.launch { player.open(items[0].toPlayItem()) } else feedRequests.tryEmit(Unit)
            }
        }
    }
    val torrentRequests = MutableStateFlow(args.firstNotNullOfOrNull(::torrentRequest))
    OpenRequests.listen(dataDir) { given ->
        given.firstNotNullOfOrNull(::torrentRequest)?.let { torrentRequests.value = it }
        scope.launch { visibility.raise() }
    }?.let { requests -> Runtime.getRuntime().addShutdownHook(Thread(requests::close, "tyba-open-shutdown")) }
    application {
        val state = rememberWindowState(size = DpSize(1280.dp, 800.dp)).also { windowState = it }
        val icon = remember { iconSvg.decodeToSvgPainter(Density(1f)) }
        val watchQuit = remember { MutableStateFlow<ActiveWatch.Hosting?>(null) }
        val quitSequence = remember {
            QuitSequence(
                active = { watch.active.value },
                ask = { active ->
                    if (active is ActiveWatch.Hosting) {
                        platform.windowMode.exitPictureInPicture()
                        visibility.raise()
                        watchQuit.value = active
                        true
                    } else {
                        false
                    }
                },
                end = { watch.endWatchForQuit(it) },
            ) {
                platform.engine.release()
                exitApplication()
            }
        }
        val quit: () -> Unit = { scope.launch { quitSequence.quit() } }
        val confirmWatchQuit: (ActiveWatch.Hosting) -> Unit = { expected -> scope.launch { quitSequence.finish(expected) } }
        val pip by platform.windowMode.inPictureInPicture.collectAsState()
        val shown by visibility.state.collectAsState()
        val visible = shown.visible
        val native = shown.native
        // why: read once, off the main thread, as it asks the session bus; until it answers nothing claims that notifications are missing
        val service by produceState(true) { value = withContext(ioDispatcher) { notificationServiceAnswers() } }
        val notifications = desktopNotifications(service, awtTray = shown.trayAvailable && !native)
        val texts = trayTexts()
        // why: shrinking the window around nothing would leave an empty corner window
        val togglePip = {
            val mode = platform.windowMode
            if (mode.inPictureInPicture.value) {
                mode.exitPictureInPicture()
            } else if (controller.nowPlaying.value != null) {
                mode.enterPictureInPicture()
            }
        }
        val keymap by remember(prefs) { prefs.prefState(ShortcutsPref) }.collectAsState()
        val trayShown = shown.trayShown
        // why: the tray sits under application {}, outside any window, so there is no lifecycle owner and the list must stay live while the window is hidden to the tray
        val syncOverview by remember(deviceSync) { deviceSync.overview() }.collectAsState(null)
        val devices = trayDevices(syncOverview)
        val show = {
            scope.launch { visibility.show() }
            Unit
        }
        // why: a click on a device or on Connect brings the window up first, then asks it for Settings > Devices, sync & backup
        val toDevices = { request: DevicesRequest ->
            scope.launch {
                visibility.raise()
                devicesRequests.emit(request)
            }
            Unit
        }
        val entries = trayMenu(
            texts,
            devices,
            TrayActions(
                open = show,
                refresh = { feed.refreshLater(RefreshMode.ALL) },
                openDevices = { id -> toDevices(DevicesRequest(deviceId = id)) },
                pairDevice = { toDevices(DevicesRequest(pair = true)) },
                syncNow = { deviceSync.syncNow() },
                quit = quit,
            ),
        )
        if (trayShown && !native) {
            Tray(icon, tray, tooltip = "Tyba", onAction = { visibility.show() }) {
                entries.forEach { e -> if (e.label == null) Separator() else Item(e.label, enabled = e.enabled, onClick = e.onClick) }
            }
        }
        // why: TrayState drops a notification sent while no Tray is collecting, so the first-close notice waits until the Tray collects; a delay, since frames may not tick with no window shown
        LaunchedEffect(trayShown, native) {
            if (trayShown && !native) {
                delay(500)
                visibility.announceOnce { title, body -> tray.sendNotification(Notification(title, body)) }
            }
        }
        val latestEntries by rememberUpdatedState(entries)
        LaunchedEffect(trayShown, native) {
            if (!trayShown || !native) return@LaunchedEffect
            val item = withContext(ioDispatcher) { runCatching { SniTray.show("Tyba", trayIcon, latestEntries, show) }.getOrNull() }
            if (item == null) {
                visibility.nativeTrayLost()
                return@LaunchedEffect
            }
            try {
                withContext(ioDispatcher) { visibility.announceOnce { title, body -> runCatching { item.notify(title, body) } } }
                // why: device states and texts change while the tray lives; each change goes out as LayoutUpdated so the host redraws
                snapshotFlow { latestEntries }.collect { next -> withContext(ioDispatcher) { runCatching { item.update(next) } } }
            } finally {
                withContext(NonCancellable + ioDispatcher) { item.close() }
            }
        }
        val close: () -> Unit = {
            when (visibility.requestClose()) {
                CloseAction.Quit -> quit()

                CloseAction.Minimize -> state.isMinimized = true

                // why: the video surface goes with the hidden window, so video pauses rather than play unseen; audio does not need it
                CloseAction.Hide -> scope.launch { controller.pauseUnseen() }
            }
        }
        // WHY: AWT runs on XWayland (see the Flatpak manifest), where always-on-top is _NET_WM_STATE_ABOVE; Wayland itself has no client-side PiP
        Window(onCloseRequest = close, visible = visible, state = state, title = "Tyba", icon = icon, undecorated = !decorated, alwaysOnTop = pip, onPreviewKeyEvent = { lockShortcut(lock, it) || windowShortcut(it, keymap, quit, close, { feed.refreshLater(RefreshMode.ALL) }, togglePip) }) {
            visibility.focused = LocalWindowInfo.current.isWindowFocused
            DisposableEffect(Unit) {
                Diagnostics.fact("render", window.renderApi.name)
                onDispose { }
            }
            DisposableEffect(visible, shown.raise) {
                if (visible) {
                    state.isMinimized = false
                    window.toFront()
                    window.requestFocus()
                }
                onDispose { }
            }
            LockOnLeave(window, lock)
            PipGeometry(pip, state, platform)
            val controls = remember { if (decorated) null else DesktopWindowControls(this, state, close, platform.windowMode) }
            Box(Modifier.fillMaxSize()) {
                App(desktop = DesktopUi(window = controls, tray = shown.trayAvailable, openFeed = feedRequests, openDevices = devicesRequests, watchQuit = watchQuit, confirmWatchQuit = confirmWatchQuit, notifications = notifications), lock = lock, torrentRequest = torrentRequests)
                if (controls != null) ResizeEdges(state)
            }
        }
    }
}
