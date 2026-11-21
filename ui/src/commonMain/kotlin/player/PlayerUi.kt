package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.LinkResolver
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController

class PlayerUi(val library: Library, val controller: PlayerController, val platform: PlayerPlatform, val downloads: DownloadManager) {
    var expanded by mutableStateOf(false)
    /** How far the app's snackbar rises to clear the floating mini-player. */
    var floatingLift by mutableStateOf(0.dp)
    fun open(item: PlayItem, startMillis: Long? = null) { controller.open(item, startMillis); expanded = true }
    /** Claimed links, cached for the session (ADR 0016). */
    val links: LinkResolver by lazy { LinkResolver(library) }
}

val LocalPlayerUi = staticCompositionLocalOf<PlayerUi> { error("PlayerUi not provided") }
