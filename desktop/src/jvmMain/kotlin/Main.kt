package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.gitlab.marcosfariasdev.tyba.core.library.desktopDataDir
import io.gitlab.marcosfariasdev.tyba.core.library.openLibrary
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.desktop.player.DesktopPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.App
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.MainScope

fun main() {
    val library = openLibrary(desktopDataDir())
    val scope = MainScope()
    var windowState: WindowState? = null
    val platform = DesktopPlayerPlatform(scope) { windowState }
    val player = PlayerUi(library, PlayerController(library, platform.engine, scope), platform)
    application {
        val state = rememberWindowState(size = DpSize(1280.dp, 800.dp)).also { windowState = it }
        Window(onCloseRequest = { platform.engine.release(); exitApplication() }, state = state, title = "Tyba") { App(library, player) }
    }
}
