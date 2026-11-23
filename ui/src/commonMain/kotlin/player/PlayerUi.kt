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
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

class PlayerUi(val library: Library, val controller: PlayerController, val platform: PlayerPlatform, val downloads: DownloadManager) {
    var expanded by mutableStateOf(false)
    /** How far the app's snackbar rises to clear the floating mini-player. */
    var floatingLift by mutableStateOf(0.dp)
    /** The comic chapter open in the reader, which covers the app while it is set (ADR 0069). */
    var reading by mutableStateOf<PlayItem?>(null)
    /** Opens [item] where it belongs: a comic chapter in the reader, anything else in the player. */
    fun open(item: PlayItem, startMillis: Long? = null) {
        // why: the reader covers the app full screen, so the sound of a video or song left playing would run under it
        if (item.type == ContentType.COMIC) { expanded = false; controller.engine.pause(); reading = item; return }
        controller.open(item, startMillis)
        expanded = true
    }
    /** Claimed links, cached for the session (ADR 0016). */
    val links: LinkResolver by lazy { LinkResolver(library) }
}

val LocalPlayerUi = staticCompositionLocalOf<PlayerUi> { error("PlayerUi not provided") }
