package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_disliked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_liked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_watch_later
import org.jetbrains.compose.resources.stringResource

/** The previews that stand for this playlist in its art and its line: it is not masked for one of its items, so one the gate blurs or hides on its row is left out. */
@Composable
fun PlaylistSummary.shownPreviews(): List<PlaylistEntry> {
    val gate = LocalContentGate.current
    return remember(previews, gate) { previews.filter { gate.visibility(it) == ContentVisibility.SHOW } }
}

/**
 * Whether the name of this playlist is masked: only one that comes from a source is, when the gate does not show that source or its channel, or
 * blurs one of the items. A name the person wrote stays.
 */
@Composable
fun PlaylistSummary.nameMasked(): Boolean {
    val source = playlist.remoteSource ?: return false
    val gate = LocalContentGate.current
    return remember(this, gate) {
        gate.visibility(source, null, playlist.remoteCreatorId, stored = true) != ContentVisibility.SHOW || entries.any { gate.visibility(it) == ContentVisibility.BLUR }
    }
}

/** What this playlist is called where it is drawn: [playlistLabel], in dots while [nameMasked]. */
@Composable
fun PlaylistSummary.shownLabel(): String = playlistLabel(playlist).let { if (nameMasked()) it.masked() else it }

@Composable
fun playlistLabel(p: Playlist): String = when (p.builtin) {
    BuiltinPlaylist.LIKED -> stringResource(CoreRes.string.playlists_liked)
    BuiltinPlaylist.DISLIKED -> stringResource(CoreRes.string.playlists_disliked)
    BuiltinPlaylist.WATCH_LATER -> stringResource(CoreRes.string.playlists_watch_later)
    null -> p.name
}
