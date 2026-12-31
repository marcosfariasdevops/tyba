package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_download_unavailable
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_download_video
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_downloaded
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_downloading
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_likes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_save
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.ryd_dislikes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.UpNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.Votes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.oneFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.hasPicture
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RoundAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playingMasked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPerform
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.SaveToPlaylistScreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download_audio
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_dislike
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_disliked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_like
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_liked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_save_to
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_watch_later_add
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_watch_later_remove
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_together
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

class PlayerActionsHost(
    /** Plays an item the player's texts and comments link to. */
    val open: (PlayItem) -> Unit,
    /** Where the playing item is now, for a Watch together session started from the actions bar. */
    val positionMillis: () -> Long,
    /** Watch together's session and start, from App. */
    val together: () -> WatchControls,
    val scope: CoroutineScope,
    val notices: Notices,
    /** What an item's menu in the player does, from the player's ViewModel. */
    val menu: ItemMenuEvents,
    /** What a link in the player's texts does, from the player's ViewModel. */
    val links: LinkEvents,
    /** The context the actions bar offers the playing item's actions in, from the player's ViewModel. */
    val context: (NowPlaying) -> ItemContext.Player,
    /** The playing item's Return YouTube Dislike counts, from the player's ViewModel; null while loading or when the integration is off. */
    val votes: () -> Votes? = { null },
    /** What plays after the playing item, from the player's ViewModel. */
    val upNext: () -> UpNext = { UpNext(emptyList(), false) },
    /** The playing item's source by its name for people, or null while it is not known. */
    val sourceName: () -> String? = { null },
)

val LocalPlayerActions = staticCompositionLocalOf<PlayerActionsHost> { error("PlayerActionsHost not provided") }

private class Action(
    val icon: ImageVector,
    val label: StringResource,
    val enabled: Boolean,
    val count: String? = null,
    val countLabel: String? = null,
    /** Set for a toggle (Like, Dislike, Watch later): whether it is on, read out as the button's state. */
    val on: Boolean? = null,
    val onClick: () -> Unit,
)

/** The Return YouTube Dislike counts for the playing item, or null while loading or when the integration is off. */
@Composable
fun playerVotes(): Votes? = LocalPlayerActions.current.votes()

/** The like count the actions bar and the details both show: the source's own, else the RYD one. */
fun playerLikes(n: NowPlaying, votes: Votes?): Long? = n.detail?.likes ?: votes?.likes

/** What can be done with [n] now, as the player's buttons and menus offer it. */
@Composable
internal fun rememberOffered(n: NowPlaying): List<ItemOffer> {
    val host = LocalPlayerActions.current
    val menu = host.menu
    val context = remember(host, n.item, n.live, n.offline, n.streams, n.audioOnly) { host.context(n) }
    val offered by remember(menu, n.item, context) { menu.offered(n.item, context) }
        .collectAsStateWithLifecycle(remember(menu, n.item, context) { menu.offeredNow(n.item, context) })
    return offered
}

@Composable
fun PlayerActions(n: NowPlaying, compact: Boolean, modifier: Modifier = Modifier) {
    val host = LocalPlayerActions.current
    val offered = rememberOffered(n)
    var saving by remember { mutableStateOf(false) }
    val notices = host.notices
    val perform = rememberPerform(host.menu.perform, n.item, notices, host.scope, { saving = true })
    val votes = playerVotes()
    val likes = playerLikes(n, votes)
    val likeCount = likes?.let(::compactCount)
    val likeLabel = likes?.let { stringResource(PlayerRes.string.player_likes, compactCount(it)) }
    val dislikes = votes?.dislikes
    val dislikeCount = dislikes?.let(::compactCount)
    val dislikeLabel = dislikes?.let { stringResource(PlayerRes.string.ryd_dislikes, compactCount(it)) }
    val actions = offered.mapNotNull { a ->
        val run = { perform(a) }
        when (a) {
            is ItemOffer.Builtin -> when (a.playlist) {
                BuiltinPlaylist.LIKED -> Action(
                    if (a.on) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp,
                    if (a.on) CoreRes.string.playlists_liked else CoreRes.string.playlists_like,
                    true,
                    likeCount,
                    likeLabel,
                    a.on,
                    run,
                )

                BuiltinPlaylist.DISLIKED -> Action(
                    if (a.on) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown,
                    if (a.on) CoreRes.string.playlists_disliked else CoreRes.string.playlists_dislike,
                    true,
                    dislikeCount,
                    dislikeLabel,
                    a.on,
                    run,
                )

                BuiltinPlaylist.WATCH_LATER -> Action(
                    if (a.on) Icons.Default.WatchLater else Icons.Outlined.WatchLater,
                    if (a.on) CoreRes.string.playlists_watch_later_remove else CoreRes.string.playlists_watch_later_add,
                    true,
                    on = a.on,
                    onClick = run,
                )
            }

            ItemOffer.SaveToPlaylist -> Action(Icons.Default.BookmarkAdd, CoreRes.string.playlists_save_to, true, onClick = run)

            is ItemOffer.Download -> when (a.offer) {
                DownloadOffer.DONE -> Action(Icons.Default.DownloadDone, PlayerRes.string.player_downloaded, false) {}
                DownloadOffer.QUEUED -> Action(Icons.Default.Downloading, PlayerRes.string.player_downloading, false) {}
                DownloadOffer.UNAVAILABLE -> Action(Icons.Default.Download, PlayerRes.string.player_download_unavailable, false) {}
                DownloadOffer.AVAILABLE, DownloadOffer.RETRY -> Action(Icons.Default.Download, CoreRes.string.dlmenu_download, true, onClick = run)
            }

            else -> null
        }
    }
    if (compact) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            actions.forEach { a ->
                val label = stringResource(a.label)
                Tip(label) {
                    val on = a.on
                    if (on == null) {
                        IconButton(a.onClick, enabled = a.enabled) { Icon(a.icon, label) }
                    } else {
                        IconToggleButton(on, { a.onClick() }, enabled = a.enabled) { Icon(a.icon, label) }
                    }
                }
                if (a.count != null) Text(a.count, style = MaterialTheme.typography.labelMedium, modifier = Modifier.semantics { contentDescription = a.countLabel.orEmpty() })
            }
        }
    } else {
        ActionBar(n, offered, perform, likeCount, dislikeCount, modifier)
    }
    if (saving) SaveToPlaylistScreen(n.item) { saving = false }
}

/**
 * Beside the title or under it (docs/player.md): connected Like | Dislike with their counts, then Save (a playlist), Download and the item menu as
 * round icon buttons. The menu holds what the bar has no button for: Watch later, the audio-only download, Watch together. What does not fit wraps.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActionBar(n: NowPlaying, offered: List<ItemOffer>, perform: (ItemOffer) -> Unit, likeCount: String?, dislikeCount: String?, modifier: Modifier) {
    val votes = listOfNotNull(offered.builtin(BuiltinPlaylist.LIKED), offered.builtin(BuiltinPlaylist.DISLIKED))
    val save = offered.firstOrNull { it is ItemOffer.SaveToPlaylist }
    val download = offered.firstOrNull { it is ItemOffer.Download } as ItemOffer.Download?
    var more by remember { mutableStateOf(false) }
    val host = LocalPlayerActions.current
    val watchStart = host.together().start(n.item, position = host.positionMillis)
    val watchAction = watchStart?.takeUnless { n.live }?.let { ItemAction(stringResource(CoreRes.string.watch_together), Icons.Default.Group, onClick = it) }
    // why: the item menu offers only a fresh download, and the button tries a failed one again as it was
    val otherFormat = download?.let { otherFormatRetry(n, it, perform) }
    FlowRow(modifier.testTag("details-actions"), Arrangement.spacedBy(Spacing.sm), Arrangement.spacedBy(Spacing.sm)) {
        if (votes.isNotEmpty()) {
            Row(Modifier.padding(end = Spacing.xs), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                votes.forEachIndexed { i, a ->
                    val liked = a.playlist == BuiltinPlaylist.LIKED
                    val shapes = when {
                        votes.size == 1 -> ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.size)
                        i == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        else -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    }
                    VoteButton(a.on, liked, if (liked) likeCount else dislikeCount, shapes) { perform(a) }
                }
            }
        }
        save?.let { RoundAction(Icons.Outlined.BookmarkAdd, stringResource(PlayerRes.string.player_save), { perform(it) }) }
        download?.let { d ->
            val (icon, label) = when (d.offer) {
                DownloadOffer.DONE -> Icons.Default.DownloadDone to PlayerRes.string.player_downloaded
                DownloadOffer.QUEUED -> Icons.Default.Downloading to PlayerRes.string.player_downloading
                DownloadOffer.UNAVAILABLE -> Icons.Default.Download to PlayerRes.string.player_download_unavailable
                DownloadOffer.AVAILABLE, DownloadOffer.RETRY -> Icons.Default.Download to CoreRes.string.dlmenu_download
            }
            RoundAction(icon, stringResource(label), { perform(d) }, enabled = d.enabled)
        }
        Box {
            RoundAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more_options), { more = true })
            ItemMenu(more, { more = false }, n.item, host.menu, extra = listOfNotNull(otherFormat, watchAction), creatorLink = false, blurred = playingMasked(n))
        }
    }
}

/** Tries the failed [download] of [n] in the format it was not asked for in; null where it did not fail and where [n] has only one. */
@Composable
internal fun otherFormatRetry(n: NowPlaying, download: ItemOffer.Download, perform: (ItemOffer) -> Unit): ItemAction? {
    if (download.offer != DownloadOffer.RETRY || n.item.oneFormat || !hasPicture(n)) return null
    val label = stringResource(if (download.audioOnly) PlayerRes.string.player_download_video else CoreRes.string.dlmenu_download_audio)
    return ItemAction(label, if (download.audioOnly) Icons.Default.Videocam else Icons.Default.Headphones) { perform(download.copy(audioOnly = !download.audioOnly)) }
}

/** Like or Dislike: its count once known, else its icon alone with a tooltip. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VoteButton(on: Boolean, liked: Boolean, count: String?, shapes: ToggleButtonShapes, onClick: () -> Unit) {
    val label = stringResource(
        when {
            liked -> if (on) CoreRes.string.playlists_liked else CoreRes.string.playlists_like
            else -> if (on) CoreRes.string.playlists_disliked else CoreRes.string.playlists_dislike
        },
    )
    Tip(label, show = count == null) {
        ToggleButton(
            on,
            { onClick() },
            Modifier.heightIn(min = Sizes.touchTarget).semantics { contentDescription = label },
            shapes = shapes,
            colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface),
            contentPadding = PaddingValues(horizontal = if (count == null) Spacing.lg else Spacing.xl),
        ) {
            val icon = when {
                liked -> if (on) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp
                else -> if (on) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown
            }
            Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
            count?.let {
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(it, maxLines = 1)
            }
        }
    }
}

private fun List<ItemOffer>.builtin(p: BuiltinPlaylist) = firstOrNull { it is ItemOffer.Builtin && it.playlist == p } as ItemOffer.Builtin?
