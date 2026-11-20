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

fun main() {
    val library = openLibrary(desktopDataDir())
    val scope = MainScope()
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
    application {
        val state = rememberWindowState(size = DpSize(1280.dp, 800.dp)).also { windowState = it }
        val icon = remember { loadSvgPainter(checkNotNull(object {}.javaClass.getResourceAsStream("/tyba.svg")), Density(1f)) }
        val quit = { platform.engine.release(); exitApplication() }
        val pip by platform.windowMode.inPictureInPicture.collectAsState()
        // WHY: AWT runs on XWayland (see the Flatpak manifest), where always-on-top is _NET_WM_STATE_ABOVE; Wayland itself has no client-side PiP
        Window(onCloseRequest = quit, state = state, title = "Tyba", icon = icon, undecorated = !decorated, alwaysOnTop = pip, onPreviewKeyEvent = { lockShortcut(lock, it) }) {
            LockOnLeave(window, lock)
            PipGeometry(pip, state, platform)
            val controls = remember { if (decorated) null else DesktopWindowControls(this, state, quit, platform.windowMode) }
            Box(Modifier.fillMaxSize()) {
                App(library, player, desktop = true, window = controls, lock = lock)
                if (controls != null) ResizeEdges(state)
            }
        }
    }
}
