package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.loadSvgPainter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.LayoutDirection
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.image.BufferedImage
import java.io.File

internal val TrayAnnouncedPref = boolPref("${DEVICE_PREFIX}desktop.trayAnnounced", PrefScope.DEVICE, false)

/**
 * The tray icon at the tray's real pixel size, drawn from the SVG into straight (non-premultiplied) ARGB.
 * why: Compose's Tray scaled a painter into a premultiplied buffer that AWT reads as straight alpha, so antialiased edges came out as a pale fringe.
 */
private fun trayBitmapPainter(): Painter {
    val size = runCatching { SystemTray.getSystemTray().trayIconSize }.getOrDefault(Dimension(22, 22))
    val scale = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.defaultTransform.scaleX
    val px = (maxOf(size.width, size.height) * maxOf(scale, 1.0)).toInt().coerceAtLeast(16)
    val svg = loadSvgPainter(checkNotNull(object {}.javaClass.getResourceAsStream("/tyba.svg")), Density(1f))
    val bitmap = ImageBitmap(px, px)
    val target = Size(px.toFloat(), px.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), target) { with(svg) { draw(target) } }
    val rendered = bitmap.toAwtImage()
    val argb = BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB)
    argb.createGraphics().apply { setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); drawImage(rendered, 0, 0, null); dispose() }
    return BitmapPainter(argb.toComposeImageBitmap())
}

/** The first close to the tray says the app is still running, so it does not look like it quit. */
private suspend fun announceTrayOnce(library: Library, tray: TrayState) {
    if (library.prefValue(TrayAnnouncedPref)) return
    library.set(TrayAnnouncedPref, true)
    val (title, body) = inTrayNotice()
    tray.sendNotification(Notification(title, body))
}

fun main() {
    val scope = MainScope()
    val crashLog = File(desktopDataDir(), "crash.log")
    installCrashLog(crashLog, scope) { outOfMemoryNotice(crashLog.path) }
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
    // why: GNOME has no tray without an extension; there "minimize when closed" minimizes the window instead
    val trayAvailable = runCatching { SystemTray.isSupported() }.getOrDefault(false)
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
        // why: the tray icon only stands in for a hidden window
        val trayIcon = remember { if (trayAvailable) trayBitmapPainter() else icon }
        if (trayAvailable && !visible) Tray(trayIcon, tray, tooltip = "Tyba", onAction = { visible = true }) {
            Item(texts.open) { visible = true }
            Item(texts.refresh) { library.refreshLater(RefreshMode.ALL) }
            Separator()
            Item(texts.quit, onClick = quit)
        }
        val trayShown = trayAvailable && !visible
        // why: TrayState drops a notification sent while no Tray is collecting, so the first-close notice waits for the Tray's frame
        LaunchedEffect(trayShown) { if (trayShown) { withFrameNanos { }; withFrameNanos { }; announceTrayOnce(library, tray) } }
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
        Window(onCloseRequest = close, visible = visible, state = state, title = "Tyba", icon = icon, undecorated = !decorated, alwaysOnTop = pip, onPreviewKeyEvent = { lockShortcut(lock, it) }) {
            focused = LocalWindowInfo.current.isWindowFocused
            LaunchedEffect(visible, raise) { if (visible) { state.isMinimized = false; window.toFront(); window.requestFocus() } }
            LockOnLeave(window, lock)
            PipGeometry(pip, state, platform)
            val controls = remember { if (decorated) null else DesktopWindowControls(this, state, close, platform.windowMode) }
            Box(Modifier.fillMaxSize()) {
                App(library, player, desktop = true, window = controls, lock = lock, tray = trayAvailable, openFeed = feedRequests)
                if (controls != null) ResizeEdges(state)
            }
        }
    }
}
