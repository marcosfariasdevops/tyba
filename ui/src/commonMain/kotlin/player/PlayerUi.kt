package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController

class PlayerUi(val library: Library, val controller: PlayerController, val platform: PlayerPlatform, val downloads: DownloadManager) {
    var expanded by mutableStateOf(false)
    fun open(item: PlayItem) { controller.open(item); expanded = true }
}

val LocalPlayerUi = staticCompositionLocalOf<PlayerUi> { error("PlayerUi not provided") }
