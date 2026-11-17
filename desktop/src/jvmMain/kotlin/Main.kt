package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.runtime.remember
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
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.desktop.download.DesktopDownloadHost
import io.gitlab.marcosfariasdev.tyba.desktop.player.DesktopPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.App
import io.gitlab.marcosfariasdev.tyba.ui.ShellVariant
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.MainScope

fun main() {
    val library = openLibrary(desktopDataDir())
    val scope = MainScope()
    var windowState: WindowState? = null
    val platform = DesktopPlayerPlatform(scope) { windowState }
    val controller = PlayerController(library, platform.engine, scope)
    // why: in-process queue while the app is open; unfinished rows resume at the next launch (grill §8)
    val downloads = DownloadManager(library, DesktopDownloadHost(desktopDataDir())).apply { start(); watchPlayback(controller, scope, library.clock) }
    val player = PlayerUi(library, controller, platform, downloads)
    application {
        val state = rememberWindowState(size = DpSize(1280.dp, 800.dp)).also { windowState = it }
        val icon = remember { loadSvgPainter(checkNotNull(object {}.javaClass.getResourceAsStream("/tyba.svg")), Density(1f)) }
        Window(onCloseRequest = { platform.engine.release(); exitApplication() }, state = state, title = "Tyba", icon = icon) { App(library, player, desktop = true, shellVariant = System.getenv("TYBA_SHELL")?.let { v -> ShellVariant.entries.firstOrNull { it.name == v } }) }
    }
}
