package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.gitlab.marcosfariasdev.tyba.ui.App

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Tyba") { App() }
}
