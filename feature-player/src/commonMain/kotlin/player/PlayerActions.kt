package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_download_unavailable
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SplitArrow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.compactCount
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPerform
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.SaveToPlaylistScreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_audio_only
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_more_downloads
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_dislike
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_disliked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_like
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_liked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_save_to
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_watch_later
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

/** The like count the actions bar and the stats row both show: the source's own, else the RYD one. */
fun playerLikes(n: NowPlaying, votes: Votes?): Long? = n.detail?.likes ?: votes?.likes

@Composable
fun PlayerActions(n: NowPlaying, compact: Boolean, modifier: Modifier = Modifier) {
    val host = LocalPlayerActions.current
    val menu = host.menu
    val context = remember(host, n.item, n.live, n.offline, n.streams, n.audioOnly) { host.context(n) }
    val offered by remember(menu, n.item, context) { menu.offered(n.item, context) }
        .collectAsStateWithLifecycle(remember(menu, n.item, context) { menu.offeredNow(n.item, context) })
    var saving by remember { mutableStateOf(false) }
    val notices = host.notices
    val perform = rememberPerform(menu.perform, n.item, notices, host.scope, { saving = true })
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

/** Under the title: connected Like | Dislike, Watch later, Save (a playlist), Download with audio only behind its arrow, then the item menu; on a narrow page only counts keep their labels, and the row scrolls if it still does not fit. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActionBar(n: NowPlaying, offered: List<ItemOffer>, perform: (ItemOffer) -> Unit, likeCount: String?, dislikeCount: String?, modifier: Modifier) {
    val like = offered.builtin(BuiltinPlaylist.LIKED)
    val dislike = offered.builtin(BuiltinPlaylist.DISLIKED)
    val later = offered.builtin(BuiltinPlaylist.WATCH_LATER)
    val save = offered.firstOrNull { it is ItemOffer.SaveToPlaylist }
    val download = offered.firstOrNull { it is ItemOffer.Download } as ItemOffer.Download?
    var more by remember { mutableStateOf(false) }
    val host = LocalPlayerActions.current
    val watchStart = host.together().start(n.item, position = host.positionMillis)
    val watchAction = watchStart?.takeUnless { n.live }?.let { ItemAction(stringResource(CoreRes.string.watch_together), Icons.Default.Group, onClick = it) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val narrow = maxWidth < ACTIONS_LABELLED
        // why: M3 keeps a few actions in the bar and the rest in the overflow; Watch later is in the item menu already, so it leaves the bar below expanded width
        val showLater = paneSizeClass(maxWidth).atLeastExpanded
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            // why: the actions scroll sideways when even their narrow forms do not fit, and the item menu stays pinned at the end
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                val votes = listOfNotNull(like, dislike)
                if (votes.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                        votes.forEachIndexed { i, a ->
                            val liked = a.playlist == BuiltinPlaylist.LIKED
                            val label = stringResource(
                                when {
                                    liked -> if (a.on) CoreRes.string.playlists_liked else CoreRes.string.playlists_like
                                    else -> if (a.on) CoreRes.string.playlists_disliked else CoreRes.string.playlists_dislike
                                },
                            )
                            val count = if (liked) likeCount else dislikeCount
                            // why: Like keeps its word on a wide bar; otherwise a vote shows its count, or its icon alone with a tooltip
                            val shown = count ?: label.takeIf { liked && !narrow }
                            val shapes = when {
                                votes.size == 1 -> ToggleButtonDefaults.shapes()
                                i == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                else -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            }
                            Tip(label, show = shown == null) {
                                ToggleButton(a.on, { perform(a) }, Modifier.semantics { contentDescription = label }, shapes = shapes) {
                                    val icon = when {
                                        liked -> if (a.on) Icons.Default.ThumbUp else Icons.Outlined.ThumbUp
                                        else -> if (a.on) Icons.Default.ThumbDown else Icons.Outlined.ThumbDown
                                    }
                                    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
                                    // why: the description already says the label; only a count adds to it
                                    shown?.let {
                                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                        Text(it, if (count == null) Modifier.clearAndSetSemantics {} else Modifier)
                                    }
                                }
                            }
                        }
                    }
                }
                later?.takeIf { showLater }?.let { a ->
                    val label = stringResource(if (a.on) CoreRes.string.playlists_watch_later_remove else CoreRes.string.playlists_watch_later_add)
                    Tip(label, show = narrow) {
                        ToggleButton(a.on, { perform(a) }, Modifier.semantics { contentDescription = label }) {
                            Icon(if (a.on) Icons.Default.WatchLater else Icons.Outlined.WatchLater, null, Modifier.size(ButtonDefaults.IconSize))
                            if (!narrow) {
                                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                Text(stringResource(CoreRes.string.playlists_watch_later), Modifier.clearAndSetSemantics {})
                            }
                        }
                    }
                }
                save?.let { a ->
                    val text = stringResource(PlayerRes.string.player_save)
                    if (narrow) {
                        Tip(text) { FilledTonalIconButton({ perform(a) }) { Icon(Icons.Default.BookmarkAdd, text) } }
                    } else {
                        FilledTonalButton({ perform(a) }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                            Icon(Icons.Default.BookmarkAdd, null, Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text(text)
                        }
                    }
                }
                download?.let { d ->
                    val (icon, label) = when (d.offer) {
                        DownloadOffer.DONE -> Icons.Default.DownloadDone to PlayerRes.string.player_downloaded
                        DownloadOffer.QUEUED -> Icons.Default.Downloading to PlayerRes.string.player_downloading
                        DownloadOffer.UNAVAILABLE -> Icons.Default.Download to PlayerRes.string.player_download_unavailable
                        DownloadOffer.AVAILABLE, DownloadOffer.RETRY -> Icons.Default.Download to CoreRes.string.dlmenu_download
                    }
                    val text = stringResource(label)
                    if (d.enabled && !d.audioOnly) {
                        DownloadSplit(text, icon, narrow, { perform(d) }, { perform(ItemOffer.Download(d.offer, audioOnly = true)) })
                    } else if (narrow) {
                        Tip(text) { FilledTonalIconButton({ perform(d) }, enabled = d.enabled) { Icon(icon, text) } }
                    } else {
                        FilledTonalButton({ perform(d) }, enabled = d.enabled, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                            Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text(text)
                        }
                    }
                }
            }
            Box {
                Tip(stringResource(CoreRes.string.common_more_options)) { IconButton({ more = true }) { Icon(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more_options)) } }
                ItemMenu(more, { more = false }, n.item, LocalPlayerActions.current.menu, extra = listOfNotNull(watchAction), creatorLink = false)
            }
        }
    }
}

/** "Download" as the leading button of a split button; the trailing arrow opens a menu with the audio-only download. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DownloadSplit(text: String, icon: ImageVector, narrow: Boolean, onFull: () -> Unit, onAudio: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val moreText = stringResource(CoreRes.string.item_menu_more_downloads)
    SplitButtonLayout(
        leadingButton = {
            Tip(text, show = narrow) {
                SplitButtonDefaults.TonalLeadingButton(onFull, if (narrow) Modifier.semantics { contentDescription = text } else Modifier) {
                    Icon(icon, null, Modifier.size(SplitButtonDefaults.LeadingIconSize))
                    if (!narrow) {
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(text, maxLines = 1)
                    }
                }
            }
        },
        trailingButton = {
            // why: the menu is anchored under the arrow that opens it
            Box {
                Tip(moreText) {
                    SplitButtonDefaults.TonalTrailingButton(open, { open = it }, Modifier.semantics { contentDescription = moreText }) { SplitArrow(open) }
                }
                DropdownMenu(open, { open = false }) {
                    DropdownMenuItem({ Text(stringResource(CoreRes.string.item_menu_audio_only)) }, {
                        open = false
                        onAudio()
                    }, leadingIcon = { Icon(Icons.Default.Headphones, null) })
                }
            }
        },
    )
}

private fun List<ItemOffer>.builtin(p: BuiltinPlaylist) = firstOrNull { it is ItemOffer.Builtin && it.playlist == p } as ItemOffer.Builtin?

// why: a content-fit width, where the labelled action buttons stop fitting in a row, not a window size class
private val ACTIONS_LABELLED = 480.dp
