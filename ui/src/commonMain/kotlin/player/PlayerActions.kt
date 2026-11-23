package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.ToggleButton
import io.gitlab.marcosfariasdev.tyba.ui.ItemMenu
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
    val notices: Notices,
)

internal val LocalPlayerActions = staticCompositionLocalOf<PlayerActionsHost> { error("PlayerActionsHost not provided") }

private class Action(
    val icon: ImageVector,
    val label: StringResource,
    val enabled: Boolean,
    val count: String? = null,
    val countLabel: String? = null,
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
    val notices = host.notices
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
                    true, likeCount, likeLabel, run,
                )
                BuiltinPlaylist.DISLIKED -> Action(
                    if (a.on) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown, if (a.on) Res.string.playlists_disliked else Res.string.playlists_dislike,
                    true, dislikeCount, dislikeLabel, run,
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
    } else ActionBar(n, offered, perform, likeCount, dislikeCount, modifier)
    if (saving) SaveToPlaylistDialog(n.item) { saving = false }
}


/** Under the title: connected Like | Dislike, Save (Watch later or a playlist), Download, then the item menu; Download drops its label on a narrow page. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActionBar(n: NowPlaying, offered: List<ItemOffer>, perform: (ItemOffer) -> Unit, likeCount: String?, dislikeCount: String?, modifier: Modifier) {
    val like = offered.builtin(BuiltinPlaylist.LIKED)
    val dislike = offered.builtin(BuiltinPlaylist.DISLIKED)
    val later = offered.builtin(BuiltinPlaylist.WATCH_LATER)
    val save = offered.firstOrNull { it is ItemOffer.SaveToPlaylist }
    val download = offered.firstOrNull { it is ItemOffer.Download } as ItemOffer.Download?
    var saveMenu by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val narrow = maxWidth < ACTIONS_LABELLED
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                like?.let { a ->
                    val label = stringResource(if (a.on) Res.string.playlists_liked else Res.string.playlists_like)
                    ToggleButton(a.on, { perform(a) }, Modifier.semantics { contentDescription = label }, shapes = ButtonGroupDefaults.connectedLeadingButtonShapes()) {
                        Icon(if (a.on) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp, null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(likeCount ?: label)
                    }
                }
                dislike?.let { a ->
                    val label = stringResource(if (a.on) Res.string.playlists_disliked else Res.string.playlists_dislike)
                    ToggleButton(a.on, { perform(a) }, Modifier.semantics { contentDescription = label }, shapes = ButtonGroupDefaults.connectedTrailingButtonShapes()) {
                        Icon(if (a.on) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown, null, Modifier.size(ButtonDefaults.IconSize))
                        dislikeCount?.let { Spacer(Modifier.width(ButtonDefaults.IconSpacing)); Text(it) }
                    }
                }
            }
            if (later != null || save != null) Box {
                FilledTonalButton({ saveMenu = true }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                    Icon(if (later?.on == true) Icons.Default.Bookmark else Icons.Default.BookmarkAdd, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(if (later?.on == true) Res.string.player_saved else Res.string.player_save))
                }
                DropdownMenu(saveMenu, { saveMenu = false }) {
                    later?.let { a ->
                        DropdownMenuItem(
                            { Text(stringResource(Res.string.playlists_watch_later)) }, { saveMenu = false; perform(a) },
                            leadingIcon = { Icon(Icons.Outlined.WatchLater, null) }, trailingIcon = { Checkbox(a.on, null) },
                        )
                    }
                    save?.let { a -> DropdownMenuItem({ Text(stringResource(Res.string.playlists_save_to)) }, { saveMenu = false; perform(a) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) }) }
                }
            }
            download?.let { d ->
                val (icon, label) = when (d.offer) {
                    DownloadOffer.DONE -> Icons.Default.DownloadDone to Res.string.player_downloaded
                    DownloadOffer.QUEUED -> Icons.Default.Downloading to Res.string.player_downloading
                    DownloadOffer.UNAVAILABLE -> Icons.Default.Download to Res.string.player_download_unavailable
                    DownloadOffer.AVAILABLE, DownloadOffer.RETRY -> Icons.Default.Download to Res.string.dlmenu_download
                }
                val text = stringResource(label)
                if (narrow) FilledTonalIconButton({ perform(d) }, enabled = d.enabled) { Icon(icon, text) }
                else FilledTonalButton({ perform(d) }, enabled = d.enabled, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text)
                }
            }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton({ more = true }) { Icon(Icons.Default.MoreVert, stringResource(Res.string.common_more_options)) }
                ItemMenu(more, { more = false }, n.item, creatorLink = false)
            }
        }
    }
}

private fun List<ItemOffer>.builtin(p: BuiltinPlaylist) = firstOrNull { it is ItemOffer.Builtin && it.playlist == p } as ItemOffer.Builtin?

private val ACTIONS_LABELLED = 480.dp
