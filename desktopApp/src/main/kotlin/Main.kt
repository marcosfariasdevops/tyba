package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import io.gitlab.marcosfariasdev.tyba.desktop.download.DesktopDownloadHost
import io.gitlab.marcosfariasdev.tyba.desktop.player.DesktopPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.desktop.tray.SniTray
import io.gitlab.marcosfariasdev.tyba.desktop.tray.TrayActions
import io.gitlab.marcosfariasdev.tyba.desktop.tray.trayMenu
import io.gitlab.marcosfariasdev.tyba.desktop.tray.trayPixmaps
import io.gitlab.marcosfariasdev.tyba.desktop.webview.DesktopWebViewBackend
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashEnvironment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.watchPlayback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.desktopDataDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.openLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.refreshLater
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.appLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClientIds
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.sharedui.App
import io.gitlab.marcosfariasdev.tyba.sharedui.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.DevicesRequest
import io.gitlab.marcosfariasdev.tyba.sharedui.appVersion
import io.gitlab.marcosfariasdev.tyba.sharedui.inTrayNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.outOfMemoryNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.trayDevices
import io.gitlab.marcosfariasdev.tyba.sharedui.trayTexts
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.NonCancellable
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
import okio.Path.Companion.toOkioPath
import org.jetbrains.compose.resources.decodeToSvgPainter
import java.awt.SystemTray
import java.io.File
import java.util.concurrent.atomic.AtomicReference

internal val TrayAnnouncedPref = boolPref("${DEVICE_PREFIX}desktop.trayAnnounced", PrefScope.DEVICE, false)

private const val WATCH_QUIT_WAIT_MILLIS = 2_000L

// why: quitting must not hang or fail on a session goodbye; peers notice a dropped connection anyway
private suspend fun Library.endWatchForQuit(expected: ActiveWatch? = null) {
    withTimeoutOrNull(WATCH_QUIT_WAIT_MILLIS) {
        runCatching { if (expected == null) watchTogether.end() else watchTogether.end(expected) }
    }
}

fun main() {
    val scope = MainScope()
    val appVersion = AtomicReference("unknown")
    scope.launch { appVersion.set(appVersion()) }
    val crashes = CrashReports.open(desktopDataDir().toOkioPath()) {
        CrashEnvironment(appVersion.get(), "${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})", "desktop, JVM ${System.getProperty("java.version")}")
    }
    installCrashLog(crashes, scope) { outOfMemoryNotice(crashes.directory.toString()) }
    openDiagnostics(desktopDataDir(), appVersion::get, scope)
    val library = openLibrary(desktopDataDir(), appVersion = runBlocking { appVersion() }).also {
        it.webView = DesktopWebViewBackend(it.cacheDir.toFile())
    }
    // why: a process exit can bypass Compose's window and tray quit actions
    Runtime.getRuntime().addShutdownHook(Thread({ runBlocking { library.endWatchForQuit() } }, "tyba-watch-shutdown"))
    trackMetered(library, scope)
    var windowState: WindowState? = null
    val platform = DesktopPlayerPlatform(scope) { windowState }
    val controller = PlayerController(library, platform.engine, scope)
    Diagnostics.watchPlayback(controller.nowPlaying, scope)
    // why: in-process queue while the app is open; unfinished rows resume at the next launch (grill §8)
    val downloads = DownloadManager(library, DesktopDownloadHost(desktopDataDir(), library.metered)).apply {
        start()
        watchPlayback(controller, scope, library.clock)
    }
    val player = PlayerUi(library, controller, platform, downloads)
    inhibitWhilePlaying(controller, library, scope)
    // why: no OS prompt yet behind OsAuth on the desktop, so the lock needs the app's own PIN or password (ADR 0012)
    val lock = library.appLock(scope, needsSecret = true)
    // why: escape hatch for window managers where the app-drawn frame misbehaves
    val decorated = System.getenv("TYBA_DECORATED") == "1"
    // why: AWT's tray is XEmbed, which KDE bridges with a white fringe; a StatusNotifierWatcher on the bus takes a native item instead (docs/ui.md)
    val nativeTray = SniTray.watcherPresent()
    val awtTray = runCatching { SystemTray.isSupported() }.getOrDefault(false)
    val visibility = WindowVisibility(
        nativeTray,
        awtTray,
        library.pref(CloseMinimizesPref).stateIn(scope, SharingStarted.Eagerly, false),
        announced = { library.prefValue(TrayAnnouncedPref) },
        markAnnounced = { library.set(TrayAnnouncedPref, true) },
        notice = { inTrayNotice() },
    )
    val iconSvg = checkNotNull(object {}.javaClass.getResourceAsStream("/tyba.svg")).use { it.readBytes() }
    val trayIcon by lazy { trayPixmaps(iconSvg) }
    val tray = TrayState()
    val feedRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val devicesRequests = MutableSharedFlow<DevicesRequest>(extraBufferCapacity = 1)
    // why: a click on a notification brings the window up from the tray or behind others, then opens the item, or the Feed for a summary
    watchUploads(library, scope, tray, { visibility.looking }) { items ->
        scope.launch {
            visibility.raise()
            // why: ADR 0012, an item opened from outside waits for the unlock and is dropped if the app goes away again
            lock.whenOpen {
                if (items.size == 1) scope.launch { player.open(items[0].toPlayItem()) } else feedRequests.tryEmit(Unit)
            }
        }
    }
    application {
        val state = rememberWindowState(size = DpSize(1280.dp, 800.dp)).also { windowState = it }
        val icon = remember { iconSvg.decodeToSvgPainter(Density(1f)) }
        val watchQuit = remember { MutableStateFlow<ActiveWatch.Hosting?>(null) }
        var quitting by remember { mutableStateOf(false) }
        val finishQuit: suspend (ActiveWatch?) -> Unit = { expected ->
            if (!quitting && library.watchTogether.active.value === expected) {
                quitting = true
                if (expected != null) library.endWatchForQuit(expected)
                // why: the session may have been replaced while sending its goodbye
                val remaining = library.watchTogether.active.value
                if (remaining == null || remaining === expected) {
                    platform.engine.release()
                    exitApplication()
                } else {
                    quitting = false
                }
            }
        }
        val quit: () -> Unit = {
            scope.launch {
                val active = library.watchTogether.active.value
                if (active is ActiveWatch.Hosting) {
                    platform.windowMode.exitPictureInPicture()
                    visibility.raise()
                    watchQuit.value = active
                } else {
                    finishQuit(active)
                }
            }
        }
        val confirmWatchQuit: (ActiveWatch.Hosting) -> Unit = { expected -> scope.launch { finishQuit(expected) } }
        val pip by platform.windowMode.inPictureInPicture.collectAsState()
        val shown by visibility.state.collectAsState()
        val visible = shown.visible
        val native = shown.native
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
        val keymap by remember(library) { library.prefState(ShortcutsPref) }.collectAsState()
        val trayShown = shown.trayShown
        val devices = trayDevices(library)
        val show = {
            scope.launch { visibility.show() }
            Unit
        }
        // why: a click on a device or on Connect brings the window up first, then asks it for Settings > Devices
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
                refresh = { library.refreshLater(RefreshMode.ALL) },
                openDevices = { id -> toDevices(DevicesRequest(deviceId = id)) },
                pairDevice = { toDevices(DevicesRequest(pair = true)) },
                syncNow = { library.deviceSync.syncNow() },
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
            val item = withContext(library.ioDispatcher) { runCatching { SniTray.show("Tyba", trayIcon, latestEntries, show) }.getOrNull() }
            if (item == null) {
                visibility.nativeTrayLost()
                return@LaunchedEffect
            }
            try {
                withContext(library.ioDispatcher) { visibility.announceOnce { title, body -> runCatching { item.notify(title, body) } } }
                // why: device states and texts change while the tray lives; each change goes out as LayoutUpdated so the host redraws
                snapshotFlow { latestEntries }.collect { next -> withContext(library.ioDispatcher) { runCatching { item.update(next) } } }
            } finally {
                withContext(NonCancellable + library.ioDispatcher) { item.close() }
            }
        }
        val close: () -> Unit = {
            when (visibility.requestClose()) {
                CloseAction.Quit -> quit()

                CloseAction.Minimize -> state.isMinimized = true

                // why: the video surface goes with the hidden window, so video pauses rather than play unseen; audio does not need it
                CloseAction.Hide -> if (library.watchTogether.session.value == null &&
                    player.controller.nowPlaying.value?.let { it.audioOnly || it.item.type == ContentType.PODCAST || it.item.type == ContentType.AUDIOBOOK } != true
                ) {
                    platform.engine.pause()
                }
            }
        }
        // WHY: AWT runs on XWayland (see the Flatpak manifest), where always-on-top is _NET_WM_STATE_ABOVE; Wayland itself has no client-side PiP
        Window(onCloseRequest = close, visible = visible, state = state, title = "Tyba", icon = icon, undecorated = !decorated, alwaysOnTop = pip, onPreviewKeyEvent = { lockShortcut(lock, it) || windowShortcut(it, keymap, quit, close, { library.refreshLater(RefreshMode.ALL) }, togglePip) }) {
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
                App(library, player, desktop = DesktopUi(window = controls, tray = shown.trayAvailable, openFeed = feedRequests, openDevices = devicesRequests, watchQuit = watchQuit, confirmWatchQuit = confirmWatchQuit), lock = lock, trackers = TrackerConfig(TrackerClientIds.ANILIST_DESKTOP.takeIf { it.isNotBlank() }?.let { TrackerClient(it, TrackerRedirects.DESKTOP) }, TrackerClientIds.MAL_DESKTOP.takeIf { it.isNotBlank() }?.let { TrackerClient(it, TrackerRedirects.DESKTOP) }, loopback = true))
                if (controls != null) ResizeEdges(state)
            }
        }
    }
}
