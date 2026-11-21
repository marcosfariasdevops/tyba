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
import io.gitlab.marcosfariasdev.tyba.core.library.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.core.library.ItemAction as ItemOffer
import io.gitlab.marcosfariasdev.tyba.ui.Notices
import io.gitlab.marcosfariasdev.tyba.ui.rememberItemActions
import io.gitlab.marcosfariasdev.tyba.ui.rememberPerform
import io.gitlab.marcosfariasdev.tyba.ui.SaveToPlaylistDialog
import io.gitlab.marcosfariasdev.tyba.ui.compactCount
import io.gitlab.marcosfariasdev.tyba.core.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.core.integrations.Votes
import io.gitlab.marcosfariasdev.tyba.core.integrations.dislikeVotes
import io.gitlab.marcosfariasdev.tyba.core.integrations.pref
import io.gitlab.marcosfariasdev.tyba.ui.rememberPref
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.StringResource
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

/** The Return YouTube Dislike counts for [n], or null while loading or when the integration is off. */
@Composable
internal fun rememberVotes(n: NowPlaying): Votes? {
    val library = LocalPlayerActions.current.player.library
    val ryd = rememberPref(library, IntegrationSwitch.RYD.pref).value
    val votes by produceState<Votes?>(null, n.item, ryd) { value = if (ryd) library.dislikeVotes(n.item) else null }
    return votes
}

/** The like count the actions bar and the stats row both show: the source's own, else the RYD one. */
internal fun playerLikes(n: NowPlaying, votes: Votes?): Long? = n.detail?.likes ?: votes?.likes

@Composable
internal fun PlayerActions(n: NowPlaying, compact: Boolean, modifier: Modifier = Modifier) {
    val host = LocalPlayerActions.current
    val library = host.player.library
    val itemActions = rememberItemActions()
    val context = remember(itemActions, n.item, n.live, n.offline, n.streams, n.audioOnly) { itemActions.player(n) }
    val offered by remember(itemActions, n.item, context) { itemActions.offered(n.item, context) }
        .collectAsState(remember(itemActions, n.item, context) { itemActions.offeredNow(n.item, context) })
    var saving by remember { mutableStateOf(false) }
    val notices = remember(host) { Notices(host.snackbar, host.scope) }
    val perform = rememberPerform(itemActions, n.item, notices, host.scope, { saving = true })
    val votes = rememberVotes(n)
    val likes = playerLikes(n, votes)
    val likeCount = likes?.let(::compactCount)
    val likeLabel = likes?.let { stringResource(Res.string.player_likes, compactCount(it)) }
    val dislikes = votes?.dislikes
    val dislikeCount = dislikes?.let(::compactCount)
    val dislikeLabel = dislikes?.let { stringResource(Res.string.ryd_dislikes, compactCount(it)) }
    val actions = offered.mapNotNull { a ->
        val run = { perform(a) }
        when (a) {
            is ItemOffer.Builtin -> when (a.playlist) {
                BuiltinPlaylist.LIKED -> Action(
                    if (a.on) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp, if (a.on) Res.string.playlists_liked else Res.string.playlists_like,
                    true, likeCount, likeLabel, a.on, run,
                )
                BuiltinPlaylist.DISLIKED -> Action(
                    if (a.on) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown, if (a.on) Res.string.playlists_disliked else Res.string.playlists_dislike,
                    true, dislikeCount, dislikeLabel, a.on, run,
                )
                BuiltinPlaylist.WATCH_LATER -> Action(
                    if (a.on) Icons.Default.WatchLater else Icons.Outlined.WatchLater,
                    if (a.on) Res.string.playlists_watch_later_remove else Res.string.playlists_watch_later_add,
                    true, onClick = run,
                )
            }
            ItemOffer.SaveToPlaylist -> Action(Icons.Default.BookmarkAdd, Res.string.playlists_save_to, true, onClick = run)
            is ItemOffer.Download -> when (a.offer) {
                DownloadOffer.DONE -> Action(Icons.Default.DownloadDone, Res.string.player_downloaded, false) {}
                DownloadOffer.QUEUED -> Action(Icons.Default.Downloading, Res.string.player_downloading, false) {}
                DownloadOffer.UNAVAILABLE -> Action(Icons.Default.Download, Res.string.player_download_unavailable, false) {}
                DownloadOffer.AVAILABLE, DownloadOffer.RETRY -> Action(Icons.Default.Download, Res.string.dlmenu_download, true, onClick = run)
            }
            else -> null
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
