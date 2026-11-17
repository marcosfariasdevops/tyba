package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.gitlab.marcosfariasdev.tyba.core.library.desktopDataDir
import io.gitlab.marcosfariasdev.tyba.core.library.openLibrary
import io.gitlab.marcosfariasdev.tyba.ui.App

fun main() {
    val library = openLibrary(desktopDataDir())
    application {
        Window(onCloseRequest = ::exitApplication, title = "Tyba") { App(library) }
    }
}
