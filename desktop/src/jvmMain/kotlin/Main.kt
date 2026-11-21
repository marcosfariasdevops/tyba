package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.loadSvgPainter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.gitlab.marcosfariasdev.tyba.core.crash.CrashEnvironment
import io.gitlab.marcosfariasdev.tyba.core.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.ui.appVersion
import java.util.concurrent.atomic.AtomicReference
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.core.download.watchPlayback
import io.gitlab.marcosfariasdev.tyba.core.library.desktopDataDir
import io.gitlab.marcosfariasdev.tyba.core.library.openLibrary
import io.gitlab.marcosfariasdev.tyba.core.lock.appLock
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.desktop.download.DesktopDownloadHost
import io.gitlab.marcosfariasdev.tyba.desktop.player.DesktopPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.App
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.TrayState
import io.gitlab.marcosfariasdev.tyba.core.library.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.core.library.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.core.library.boolPref
import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.library.refreshLater
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import kotlinx.coroutines.flow.MutableSharedFlow
import io.gitlab.marcosfariasdev.tyba.ui.inTrayNotice
import io.gitlab.marcosfariasdev.tyba.ui.outOfMemoryNotice
import io.gitlab.marcosfariasdev.tyba.ui.trayTexts
import io.gitlab.marcosfariasdev.tyba.desktop.tray.MenuEntry
import io.gitlab.marcosfariasdev.tyba.desktop.tray.SniTray
import io.gitlab.marcosfariasdev.tyba.desktop.tray.trayPixmaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import java.awt.SystemTray
import java.io.File

internal val TrayAnnouncedPref = boolPref("${DEVICE_PREFIX}desktop.trayAnnounced", PrefScope.DEVICE, false)

/** The first close to the tray says the app is still running, so it does not look like it quit; [send] posts the title and body. */
private suspend fun announceTrayOnce(library: Library, send: (String, String) -> Unit) {
    if (library.prefValue(TrayAnnouncedPref)) return
    library.set(TrayAnnouncedPref, true)
    val (title, body) = inTrayNotice()
    send(title, body)
}

fun main() {
    val scope = MainScope()
    val appVersion = AtomicReference("unknown")
    scope.launch { appVersion.set(appVersion()) }
    val crashes = CrashReports.open(desktopDataDir()) {
        CrashEnvironment(appVersion.get(), "${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})", "desktop, JVM ${System.getProperty("java.version")}")
    }
    installCrashLog(crashes, scope) { outOfMemoryNotice(crashes.directory.path) }
    val library = openLibrary(desktopDataDir())
    trackMetered(library, scope)
    var windowState: WindowState? = null
    val platform = DesktopPlayerPlatform(scope) { windowState }
    val controller = PlayerController(library, platform.engine, scope)
    // why: in-process queue while the app is open; unfinished rows resume at the next launch (grill §8)
    val downloads = DownloadManager(library, DesktopDownloadHost(desktopDataDir(), library.metered)).apply { start(); watchPlayback(controller, scope, library.clock) }
    val player = PlayerUi(library, controller, platform, downloads)
    // why: no OS prompt yet behind OsAuth on the desktop, so the lock needs the app's own PIN or password (ADR 0017)
    val lock = library.appLock(scope, needsSecret = true)
    // why: escape hatch for window managers where the app-drawn frame misbehaves
    val decorated = System.getenv("TYBA_DECORATED") == "1"
    // why: AWT's tray is XEmbed, which KDE bridges with a white fringe; a StatusNotifierWatcher on the bus takes a native item instead (ADR 0032)
    val nativeTray = SniTray.watcherPresent()
    val awtTray = runCatching { SystemTray.isSupported() }.getOrDefault(false)
    // why: GNOME has no tray without an extension; there "minimize when closed" minimizes the window instead
    val trayAvailable = nativeTray || awtTray
    val trayIcon by lazy { trayPixmaps(checkNotNull(object {}.javaClass.getResourceAsStream("/tyba.svg")).use { it.readBytes() }) }
    val tray = TrayState()
    var visible by mutableStateOf(true)
    var focused = true
    var raise by mutableIntStateOf(0)
    val feedRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    // why: a click on a notification brings the window up from the tray or behind others, then opens the item, or the Feed for a summary
    watchUploads(library, scope, tray, { visible && focused }) { items ->
        scope.launch {
            visible = true
            raise++
            if (items.size == 1) player.open(items[0].toPlayItem()) else feedRequests.tryEmit(Unit)
        }
    }
    application {
        val state = rememberWindowState(size = DpSize(1280.dp, 800.dp)).also { windowState = it }
        val icon = remember { loadSvgPainter(checkNotNull(object {}.javaClass.getResourceAsStream("/tyba.svg")), Density(1f)) }
        val quit = { platform.engine.release(); exitApplication() }
        val pip by platform.windowMode.inPictureInPicture.collectAsState()
        val minimizes by remember { library.pref(CloseMinimizesPref) }.collectAsState(false)
        val closeToTray = trayAvailable && minimizes
        val texts = trayTexts()
        // why: shrinking the window around nothing would leave an empty corner window
        val togglePip = {
            val mode = platform.windowMode
            if (mode.inPictureInPicture.value) mode.exitPictureInPicture() else if (controller.nowPlaying.value != null) mode.enterPictureInPicture()
        }
        var native by remember { mutableStateOf(nativeTray) }
        // why: the tray icon only stands in for a hidden window
        val trayShown = trayAvailable && !visible
        if (trayShown && !native) Tray(icon, tray, tooltip = "Tyba", onAction = { visible = true }) {
            Item(texts.open) { visible = true }
            Item(texts.refresh) { library.refreshLater(RefreshMode.ALL) }
            Separator()
            Item(texts.quit, onClick = quit)
        }
        // why: TrayState drops a notification sent while no Tray is collecting, so the first-close notice waits until the Tray collects; a delay, since frames may not tick with no window shown
        LaunchedEffect(trayShown, native) { if (trayShown && !native) { delay(500); announceTrayOnce(library) { title, body -> tray.sendNotification(Notification(title, body)) } } }
        LaunchedEffect(trayShown, native, texts.open, texts.refresh, texts.quit) {
            if (!trayShown || !native) return@LaunchedEffect
            val show = { scope.launch { visible = true }; Unit }
            val menu = listOf(
                MenuEntry(1, texts.open, show),
                MenuEntry(2, texts.refresh) { library.refreshLater(RefreshMode.ALL) },
                MenuEntry(3, null),
                MenuEntry(4, texts.quit) { scope.launch { quit() } },
            )
            val item = withContext(Dispatchers.IO) { runCatching { SniTray.show("Tyba", trayIcon, menu, show) }.getOrNull() }
            if (item == null) {
                // why: the watcher went away since start; the AWT tray takes over, or with none the window comes back rather than vanish
                native = false
                if (!awtTray) visible = true
                return@LaunchedEffect
            }
            try {
                withContext(Dispatchers.IO) { announceTrayOnce(library) { title, body -> runCatching { item.notify(title, body) } } }
                awaitCancellation()
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { item.close() }
            }
        }
        val close: () -> Unit = {
            if (!minimizes) quit()
            else if (!closeToTray) state.isMinimized = true
            else {
                // why: the video surface goes with the hidden window, so playback stops rather than play unseen
                platform.engine.pause()
                visible = false
            }
        }
        // WHY: AWT runs on XWayland (see the Flatpak manifest), where always-on-top is _NET_WM_STATE_ABOVE; Wayland itself has no client-side PiP
        Window(onCloseRequest = close, visible = visible, state = state, title = "Tyba", icon = icon, undecorated = !decorated, alwaysOnTop = pip, onPreviewKeyEvent = { lockShortcut(lock, it) || windowShortcut(it, quit, close, { library.refreshLater(RefreshMode.ALL) }, togglePip) }) {
            focused = LocalWindowInfo.current.isWindowFocused
            LaunchedEffect(visible, raise) { if (visible) { state.isMinimized = false; window.toFront(); window.requestFocus() } }
            LockOnLeave(window, lock)
            PipGeometry(pip, state, platform)
            // why: remember keeps the first controls, so they must call the latest close, not the one built before the pref loaded
            val currentClose by rememberUpdatedState(close)
            val controls = remember { if (decorated) null else DesktopWindowControls(this, state, { currentClose() }, platform.windowMode) }
            Box(Modifier.fillMaxSize()) {
                App(library, player, desktop = true, window = controls, lock = lock, tray = trayAvailable, openFeed = feedRequests)
                if (controls != null) ResizeEdges(state)
            }
        }
    }
}
