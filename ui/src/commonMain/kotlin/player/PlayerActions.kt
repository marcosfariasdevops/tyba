package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadChoice
import io.gitlab.marcosfariasdev.tyba.core.download.chooseDownload
import io.gitlab.marcosfariasdev.tyba.core.library.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.builtinsContaining
import io.gitlab.marcosfariasdev.tyba.core.library.toggleBuiltin
import io.gitlab.marcosfariasdev.tyba.ui.SaveToPlaylistDialog
import io.gitlab.marcosfariasdev.tyba.ui.compactCount
import io.gitlab.marcosfariasdev.tyba.core.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.core.integrations.Votes
import io.gitlab.marcosfariasdev.tyba.core.integrations.dislikeVotes
import io.gitlab.marcosfariasdev.tyba.core.integrations.integrationSwitch
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

internal class PlayerActionsHost(
    val player: PlayerUi,
    val scope: CoroutineScope,
    val snackbar: SnackbarHostState,
)

internal val LocalPlayerActions = staticCompositionLocalOf<PlayerActionsHost> { error("PlayerActionsHost not provided") }

private class Action(
    val icon: ImageVector,
    val label: StringResource,
    val enabled: Boolean,
    val count: String? = null,
    val countLabel: String? = null,
    /** On: drawn filled, so a toggled like or dislike reads at a glance. */
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
internal fun PlayerActions(n: NowPlaying, compact: Boolean, modifier: Modifier = Modifier) {
    val host = LocalPlayerActions.current
    val downloads by remember(host.player) { host.player.downloads.downloads() }.collectAsState(emptyList())
    val library = host.player.library
    val builtins by remember(library, n.item) { library.builtinsContaining(n.item) }.collectAsState(emptySet())
    var saving by remember { mutableStateOf(false) }
    fun toggle(b: BuiltinPlaylist, label: StringResource) {
        host.scope.launch {
            if (library.toggleBuiltin(b, n.item)) host.snackbar.showSnackbar(getString(Res.string.playlists_saved, getString(label)))
        }
    }
    val ryd by remember(library) { library.integrationSwitch(IntegrationSwitch.RYD) }.collectAsState(false)
    val votes by produceState<Votes?>(null, n.item, ryd) { value = if (ryd) library.dislikeVotes(n.item) else null }
    val likes = n.detail?.likes ?: votes?.likes
    val likeCount = likes?.let(::compactCount)
    val likeLabel = likes?.let { stringResource(Res.string.player_likes, compactCount(it)) }
    val dislikes = votes?.dislikes
    val dislikeCount = dislikes?.let(::compactCount)
    val dislikeLabel = dislikes?.let { stringResource(Res.string.ryd_dislikes, compactCount(it)) }
    val liked = BuiltinPlaylist.LIKED in builtins
    val disliked = BuiltinPlaylist.DISLIKED in builtins
    val later = BuiltinPlaylist.WATCH_LATER in builtins
    val actions = buildList {
        add(
            Action(if (liked) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp, if (liked) Res.string.playlists_liked else Res.string.playlists_like, true, likeCount, likeLabel, liked) {
                toggle(BuiltinPlaylist.LIKED, Res.string.playlists_liked)
            },
        )
        add(
            Action(if (disliked) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown, if (disliked) Res.string.playlists_disliked else Res.string.playlists_dislike, true, dislikeCount, dislikeLabel, disliked) {
                toggle(BuiltinPlaylist.DISLIKED, Res.string.playlists_disliked)
            },
        )
        add(
            Action(
                if (later) Icons.Default.WatchLater else Icons.Outlined.WatchLater,
                if (later) Res.string.playlists_watch_later_remove else Res.string.playlists_watch_later_add,
                true,
            ) { toggle(BuiltinPlaylist.WATCH_LATER, Res.string.playlists_watch_later) },
        )
        add(Action(Icons.Default.BookmarkAdd, Res.string.playlists_save_to, true) { saving = true })
        if (!n.live) {
            val status = downloads.firstOrNull { it.source == n.item.source && it.itemId == n.item.itemId }?.status
            val unavailable = n.streams?.let {
                chooseDownload(it, n.item.type, null, n.audioOnly, null, host.player.downloads.supportsManifests)
            } is DownloadChoice.Unavailable
            add(
                when {
                    n.offline || status == DownloadStatus.DONE -> Action(Icons.Default.DownloadDone, Res.string.player_downloaded, false) {}
                    status == DownloadStatus.QUEUED || status == DownloadStatus.RUNNING ->
                        Action(Icons.Default.Downloading, Res.string.player_downloading, false) {}
                    unavailable -> Action(Icons.Default.Download, Res.string.player_download_unavailable, false) {}
                    else -> Action(Icons.Default.Download, Res.string.player_download, true) {
                        host.scope.launch {
                            host.player.downloads.download(n.item, audioOnly = n.audioOnly)
                            host.snackbar.showSnackbar(getString(Res.string.player_download_added))
                        }
                    }
                },
            )
        }
    }
    if (compact) Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        actions.forEach { a ->
            IconButton(a.onClick, enabled = a.enabled) { Icon(a.icon, stringResource(a.label)) }
            if (a.count != null) Text(a.count, style = MaterialTheme.typography.labelMedium, modifier = Modifier.semantics { contentDescription = a.countLabel.orEmpty() })
        }
    } else Row(modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        actions.forEach { a ->
            val content: @Composable RowScope.() -> Unit = {
                Icon(a.icon, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(a.label))
                if (a.count != null) {
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(a.count, Modifier.semantics { contentDescription = a.countLabel.orEmpty() })
                }
            }
            if (a.selected) Button(a.onClick, enabled = a.enabled, contentPadding = ButtonDefaults.ButtonWithIconContentPadding, content = content)
            else FilledTonalButton(a.onClick, enabled = a.enabled, contentPadding = ButtonDefaults.ButtonWithIconContentPadding, content = content)
        }
    }
    if (saving) SaveToPlaylistDialog(n.item) { saving = false }
}
