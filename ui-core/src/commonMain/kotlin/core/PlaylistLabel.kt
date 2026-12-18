package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_disliked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_liked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_watch_later
import org.jetbrains.compose.resources.stringResource

@Composable
fun playlistLabel(p: Playlist): String = when (p.builtin) {
    BuiltinPlaylist.LIKED -> stringResource(CoreRes.string.playlists_liked)
    BuiltinPlaylist.DISLIKED -> stringResource(CoreRes.string.playlists_disliked)
    BuiltinPlaylist.WATCH_LATER -> stringResource(CoreRes.string.playlists_watch_later)
    null -> p.name
}
