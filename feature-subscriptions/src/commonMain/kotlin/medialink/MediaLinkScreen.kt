package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.match_play_on
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_add_member
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_avatar
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_continue
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_edit_members
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_failed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_follow
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_gone
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_member_failed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_member_failed_badge
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_member_label
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_name
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_not_followed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_recent
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_recent_empty
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_reference_note
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_rename
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_unfollow
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_unlink
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_unlink_body
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_unlink_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.media_link_watched
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.source_order_down
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.source_order_up
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelTabs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.opensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MemberContinue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MemberState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MemberView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.RecentItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButtonStyle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MemberIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ReorderableItems
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionsFactory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesItemsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.group
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.memberTypeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSeriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.seriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.span
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.watchTime
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelItemsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.PlaylistArt
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.channelBody
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.rememberChannelBody
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_reference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** What the media link page asks of its ViewModel; each is one of [MediaLinkViewModel]'s functions or values. */
class MediaLinkEvents(
    val onTab: (String) -> Unit,
    val onRenaming: (Boolean) -> Unit,
    val onEditing: (Boolean) -> Unit,
    val onAddingMember: (Boolean) -> Unit,
    val onRefresh: () -> Unit,
    val onRename: (String) -> Unit,
    val onAvatar: (MemberKey) -> Unit,
    val onPreferred: (String?) -> Unit,
    val onReorder: (List<MemberKey>) -> Unit,
    val onFollow: (MemberKey) -> Unit,
    val onUnfollow: (MemberKey) -> Unit,
    val onUnlink: (MemberKey) -> Unit,
    val onDensity: (FeedDensity) -> Unit,
    val onSfwOff: () -> Unit,
    val setOwnCover: suspend (source: String, refId: String, image: ByteArray) -> Unit,
    val menu: ItemMenuEvents,
    val links: LinkEvents,
    val playlistArt: PlaylistArt,
    val tabs: (CoroutineScope, String, String) -> ChannelTabs,
    val sections: SectionsFactory,
)

/**
 * A media link's page (ADR 0006 "The page"), laid out as the channel and series pages: the header (avatar, name, member chips, actions)
 * beside the content from an expanded width and its first row when narrower, a Continue row, then Recent and one tab per member. Its state is
 * [viewModel]'s; an item plays through [onPlay].
 */
@Composable
fun MediaLinkScreen(route: MediaLinkRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, viewModel: MediaLinkViewModel = koinViewModel(parameters = mediaLinkParameters(route))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val prefs = koinInject<PrefStore>()
    val events = remember(viewModel) {
        MediaLinkEvents(
            viewModel::selectTab,
            viewModel::showRename,
            viewModel::showEditMembers,
            viewModel::showAddMember,
            viewModel::refresh,
            viewModel::rename,
            viewModel::setAvatar,
            viewModel::setPreferredSource,
            viewModel::reorder,
            viewModel::follow,
            viewModel::unfollow,
            viewModel::unlink,
            viewModel::setDensity,
            viewModel::sfwOff,
            viewModel::setOwnCover,
            viewModel.menu,
            viewModel.links,
            viewModel.playlistArt,
            viewModel.tabs,
            viewModel.sections,
        )
    }
    MediaLinkContent(state, items, events, route, onPlay, onBack, prefs)
}

@Composable
private fun MediaLinkContent(state: MediaLinkUiState, items: MediaLinkItems, events: MediaLinkEvents, route: MediaLinkRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, prefs: PrefStore? = null) {
    val page = state.page
    val link = page?.link
    val density = items.density
    val sources = items.sources
    val extensions = sources.installed.orEmpty()
    val icons = sources.extensionIcons
    val shell = LocalShell.current
    val tabKey = state.tabKey
    val reload = state.reload
    val title = link?.name ?: route.name.orEmpty()
    val selected = page?.members?.firstOrNull { it.view.tabKey == tabKey }
    // why: only the open member's body is composed, so each member's own page is fetched when its tab is first opened
    val memberKey = selected?.view?.key
    val content = items.member?.takeIf { it.key == memberKey }
    val channel = if (selected != null && memberKey != null && memberKey.kind == SubscriptionKind.CHANNEL && !memberKey.isReference) {
        key(memberKey) {
            val scope = rememberCoroutineScope()
            val holder = remember(memberKey) { events.tabs(scope, memberKey.source, memberKey.refId) }
            rememberChannelBody(holder, content?.local, memberKey.source, memberKey.refId, selected.view.name, selected.view.avatar, content?.channel, prefs)
        }
    } else {
        null
    }
    val hiddenBy = content?.hiddenBy
    val channelItems = remember(items.statuses, hiddenBy, events, onPlay) { ChannelItemsUi(items.statuses, events.menu, events.links, hiddenBy, events.onSfwOff, events.playlistArt, onPlay) }
    val series = if (selected != null && memberKey != null && memberKey.kind == SubscriptionKind.SERIES && !memberKey.isReference) {
        key(memberKey) {
            val seriesItems = remember(items.statuses, items.covers, events) { SeriesItemsUi(items.statuses, events.menu, events.onSfwOff, items.covers, events.setOwnCover) }
            rememberSeriesBody(events.sections, seriesItems, memberKey.source, memberKey.refId, content?.series, reload, selected.view.member.type)
        }
    } else {
        null
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val scroll = rememberBarScroll(BarKind.Medium)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(title, onBack = onBack, scroll = scroll, flexible = true) {
                // why: a series tab lists its entries as rows, as the series page does, so the View button is only for the card grids
                if (series == null) ViewAction(LayoutScreen.CHANNEL, density, width, events.onDensity)
                if (link != null) {
                    OverflowAction { close ->
                        OverflowItem(stringResource(SubscriptionsRes.string.media_link_rename), Icons.Default.Edit) {
                            close()
                            events.onRenaming(true)
                        }
                        OverflowItem(stringResource(SubscriptionsRes.string.media_link_edit_members), Icons.Default.Group) {
                            close()
                            events.onEditing(true)
                        }
                        OverflowItem(stringResource(SubscriptionsRes.string.media_link_add_member), Icons.Default.PersonAdd) {
                            close()
                            events.onAddingMember(true)
                        }
                    }
                }
            }
            LoadingBar(page?.members?.any { it.loading } == true || channel?.state?.loading == true)
            if (state.gone) {
                EmptyState(Icons.Default.LinkOff, stringResource(SubscriptionsRes.string.media_link_gone))
                return@Column
            }
            val p = page ?: return@Column
            val d = density
            val header: @Composable (Dp) -> Unit = { inset ->
                LinkHeader(p, state.watchedMillis, sources, inset, events)
            }
            HeaderBeside(width, "link", { inset, _ -> header(inset) }) { mainWidth, beside ->
                val layout = if (series != null) gridLayout(FeedDensity.LIST, mainWidth, multiColumnList = false) else gridLayout(d, mainWidth)
                RefreshBox(state.refreshing, events.onRefresh) {
                    MediaGrid(layout) {
                        if (!beside) item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header(layout.inset) }
                        if (p.continues.isNotEmpty()) {
                            item(key = "continue", span = { GridItemSpan(maxLineSpan) }, contentType = "continue") {
                                ContinueRow(p.continues, state.progress, layout.inset, onPlay)
                            }
                        }
                        item(key = "link-tabs", span = { GridItemSpan(maxLineSpan) }, contentType = "tabs") {
                            MemberTabs(p, tabKey, layout.inset, events.onTab)
                        }
                        if (selected == null) {
                            recentItems(p.recent, layout, extensions, icons, items.statuses, events.menu, onPlay)
                        } else {
                            selected.error?.let { e ->
                                item(key = "member-error", span = { GridItemSpan(maxLineSpan) }) {
                                    Text(stringResource(SubscriptionsRes.string.media_link_member_failed, e), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
                                }
                            }
                            when {
                                selected.view.key.isReference -> item(key = "member-ref", span = { GridItemSpan(maxLineSpan) }) {
                                    EmptyState(Icons.Outlined.VideoLibrary, stringResource(SubscriptionsRes.string.media_link_reference_note), Modifier.heightIn(max = 320.dp))
                                }

                                channel != null -> channelBody(channel, layout, mainWidth, channelItems, onPlay, shell.nav::openPlaylist)

                                series != null -> seriesBody(series, layout, open = onPlay)
                            }
                        }
                    }
                }
            }
        }
    }

    val l = link
    if (state.renaming && l != null) {
        var name by remember { mutableStateOf(l.name) }
        AlertDialog(
            onDismissRequest = { events.onRenaming(false) },
            title = { Text(stringResource(SubscriptionsRes.string.media_link_rename)) },
            text = { OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(SubscriptionsRes.string.media_link_name)) }, singleLine = true) },
            confirmButton = {
                ConfirmButton(stringResource(CoreRes.string.common_save), Icons.Default.Check, {
                    events.onRename(name)
                    events.onRenaming(false)
                }, enabled = name.isNotBlank())
            },
            dismissButton = { TextButton({ events.onRenaming(false) }) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )
    }
    if (state.editing && l != null) EditMembersDialog(sources, l, page.members, state.error, events, onAddMember = { events.onAddingMember(true) }) { events.onEditing(false) }
    if (state.addingMember && l != null) AddMemberScreen(l) { events.onAddingMember(false) }
    // why: removing members down to one removes the media link, so the page has nothing left to show
    val backNow by rememberUpdatedState(onBack)
    val gone = state.gone
    DisposableEffect(gone) {
        if (gone) backNow()
        onDispose {}
    }
}

/** The header: avatar, name, total watch time, the member chips (each opens its tab) and the page's actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkHeader(
    page: MediaLinkPage,
    watchedMillis: Long,
    sources: InstalledSources,
    inset: Dp,
    events: MediaLinkEvents,
) {
    val extensions = sources.installed.orEmpty()
    val link = page.link
    var preferring by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = inset, vertical = Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clearAndSetSemantics {}) { Avatar(link.name, link.avatar, Sizes.avatarLarge, source = link.avatarMember?.source) }
            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                Text(link.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(SubscriptionsRes.string.media_link), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (watchedMillis > 0) {
                    Text(
                        stringResource(SubscriptionsRes.string.media_link_watched, watchTime(watchedMillis)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        FlowRow(Modifier.padding(top = Spacing.md).testTag("link-members"), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            page.members.forEach { m -> MemberChip(m, sources) { events.onTab(m.view.tabKey) } }
        }
        FlowRow(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            TextButton({ events.onRenaming(true) }) { Text(stringResource(SubscriptionsRes.string.media_link_rename)) }
            Box {
                TextButton({ picking = true }, Modifier.testTag("link-avatar")) {
                    Text(stringResource(SubscriptionsRes.string.media_link_avatar))
                    Icon(Icons.Default.ArrowDropDown, null)
                }
                DropdownMenu(picking, { picking = false }) {
                    link.members.filter { it.avatar != null }.forEach { m ->
                        DropdownMenuItem(
                            { Text(m.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            {
                                picking = false
                                events.onAvatar(m.key)
                            },
                            leadingIcon = { Box(Modifier.clearAndSetSemantics {}) { Avatar(m.name, m.avatar, 24.dp, source = m.key.source) } },
                            trailingIcon = if (m.key == link.avatarMember) ({ Icon(Icons.Default.Check, null) }) else null,
                        )
                    }
                }
            }
            Box {
                TextButton({ preferring = true }, Modifier.testTag("link-preference")) {
                    Text(preferenceLabel(link.link.preferredSource, extensions), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Default.ArrowDropDown, null)
                }
                DropdownMenu(preferring, { preferring = false }) {
                    PreferenceChoices(link.sources.filter { it.isNotEmpty() }, link.link.preferredSource, extensions) { s ->
                        preferring = false
                        events.onPreferred(s)
                    }
                }
            }
            TextButton({ events.onEditing(true) }, Modifier.testTag("link-edit-members")) { Text(stringResource(SubscriptionsRes.string.media_link_edit_members)) }
        }
    }
}

/** What a member is, in words: its name, its type and its source, and whether it is followed, on no source, or failed to load. */
@Composable
private fun memberDescription(m: MemberState, extensions: List<InstalledExtension>): String {
    val v = m.view
    val type = memberTypeLabel(v.key.kind, v.member.type)
    val base = if (v.key.isReference) {
        listOf(v.name, type, stringResource(CoreRes.string.media_link_reference)).joinToString(", ")
    } else {
        stringResource(SubscriptionsRes.string.media_link_member_label, v.name, type, sourceLabel(v.key.source, extensions))
    }
    return listOfNotNull(
        base,
        if (!v.followed && !v.key.isReference) stringResource(SubscriptionsRes.string.media_link_not_followed) else null,
        m.error?.let { stringResource(SubscriptionsRes.string.media_link_member_failed_badge) },
    ).joinToString(", ")
}

/** A member as a chip: its source and type icons and its name; tonal when followed, outlined when not, with an error mark when it failed. */
@Composable
private fun MemberChip(m: MemberState, sources: InstalledSources, onClick: () -> Unit) {
    val v = m.view
    val description = memberDescription(m, sources.installed.orEmpty())
    AssistChip(
        onClick = onClick,
        label = { Text(v.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.testTag("link-member").semantics { contentDescription = description },
        leadingIcon = { MemberIcons(listOf(v.key to v.member.type), sources, 16.dp) },
        trailingIcon = m.error?.let { { Icon(Icons.Default.Warning, null, Modifier.size(AssistChipDefaults.IconSize), tint = MaterialTheme.colorScheme.error) } },
        colors = if (v.followed) AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else AssistChipDefaults.assistChipColors(),
        border = if (v.followed) null else AssistChipDefaults.assistChipBorder(true),
    )
}

/** One button per series member with history (docs/library.md), labelled in its own terms: "Comic · Ch. 40 · p. 8/20". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContinueRow(continues: List<MemberContinue>, progress: Map<String, HistoryEntry>, inset: Dp, onPlay: (PlayItem) -> Unit) {
    Column(Modifier.padding(horizontal = inset, vertical = Spacing.xs)) {
        Text(stringResource(SubscriptionsRes.string.media_link_continue), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(Modifier.padding(top = Spacing.xs).testTag("link-continue"), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            continues.forEach { c ->
                val item = c.next.item
                val type = c.type ?: item.type
                val label = listOfNotNull(
                    memberTypeLabel(SubscriptionKind.SERIES, type),
                    item.entry?.let { entryLabel(Terms.of(type), it.section, it.number) },
                    pageProgress(progress[c.key.source + "/" + item.itemId]),
                ).joinToString(" · ")
                val comic = item.type.readable
                HeaderButton(if (comic) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.PlayArrow, label, { onPlay(item) }, HeaderButtonStyle.TONAL)
            }
        }
    }
}

/** Recent, then one tab per member in member order, each with a small error mark when its fetch failed. */
@Composable
private fun MemberTabs(page: MediaLinkPage, selected: String, inset: Dp, onSelect: (String) -> Unit) {
    val keys = listOf(RECENT_TAB) + page.members.map { it.view.tabKey }
    val tabText: @Composable (String, Boolean) -> Unit = { text, on ->
        Text(
            text,
            Modifier.padding(horizontal = Spacing.md),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall,
            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    PrimaryScrollableTabRow(keys.indexOf(selected).coerceAtLeast(0), Modifier.testTag("link-tabs"), minTabWidth = 0.dp, edgePadding = (inset - Spacing.md).coerceAtLeast(0.dp)) {
        Tab(selected == RECENT_TAB, { onSelect(RECENT_TAB) }, Modifier.height(48.dp).testTag("link-tab-recent")) { tabText(stringResource(SubscriptionsRes.string.media_link_recent), selected == RECENT_TAB) }
        page.members.forEach { m ->
            val k = m.view.tabKey
            val failed = m.error?.let { stringResource(SubscriptionsRes.string.media_link_member_failed_badge) }
            Tab(selected == k, { onSelect(k) }, Modifier.height(48.dp).testTag("link-tab-member")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    tabText(m.view.name, selected == k)
                    if (failed != null) Icon(Icons.Default.Warning, failed, Modifier.padding(end = Spacing.sm).size(16.dp), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/** Recent as the Feed shows items: each copy group once, with its source badge and the other copies' icons and Play on actions. */
private fun LazyGridScope.recentItems(
    recent: List<RecentItem>,
    layout: GridLayout,
    extensions: List<InstalledExtension>,
    icons: Map<String, ByteArray>,
    statuses: ItemStatuses,
    menu: ItemMenuEvents,
    open: (PlayItem) -> Unit,
) {
    if (recent.isEmpty()) {
        item(key = "recent-empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.Outlined.VideoLibrary, stringResource(SubscriptionsRes.string.media_link_recent_empty), Modifier.heightIn(max = 320.dp))
        }
    } else {
        items(recent, key = { "recent/" + it.item.source + "/" + it.item.itemId }, contentType = { "item" }) { r ->
            val item = r.item
            val play = item.toPlayItem()
            val also = r.otherCopies.map { SourceBadge(sourceLabel(it.source, extensions), icons[it.source]) }
            val actions = r.otherCopies.mapIndexed { i, copy -> ItemAction(stringResource(SubscriptionsRes.string.match_play_on, also[i].name), Icons.Default.PlayArrow) { open(copy.toPlayItem()) } }
            val meta = listOfNotNull(creatorLine(play), item.publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ")
            MediaEntry(statuses.of(play), menu, { open(play) }, layout, meta = meta, actions = actions, source = SourceBadge(sourceLabel(item.source, extensions), icons[item.source], also))
        }
    }
}

/**
 * Edit members: drag a member's grip, or use Move up and Move down, to reorder the tabs; Follow or Unfollow each one; remove one, which
 * removes the media link once one member is left (the page then closes); [onAddMember] opens Add member.
 */
@Composable
private fun EditMembersDialog(sources: InstalledSources, link: MediaLinkView, states: List<MemberState>, error: String?, events: MediaLinkEvents, onAddMember: () -> Unit, onDismiss: () -> Unit) {
    val extensions = sources.installed.orEmpty()
    var removing by remember { mutableStateOf<MemberView?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SubscriptionsRes.string.media_link_edit_members), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("link-edit-list")) {
                error?.let { Text(stringResource(SubscriptionsRes.string.media_link_failed, it), Modifier.padding(bottom = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                ReorderableItems(link.members, onCommit = { order -> events.onReorder(order.map { it.key }) }) { m, reorder ->
                    val up = stringResource(SubscriptionsRes.string.source_order_up, m.name)
                    val down = stringResource(SubscriptionsRes.string.source_order_down, m.name)
                    val state = states.firstOrNull { it.view.key == m.key } ?: MemberState(m, loading = false, error = null)
                    val description = memberDescription(state, extensions)
                    Row(
                        Modifier.fillMaxWidth().testTag("link-edit-member").semantics {
                            // why: dragging is not possible with a screen reader or a keyboard, so the same move is an action of the row
                            customActions = listOfNotNull(
                                if (reorder.index > 0) {
                                    CustomAccessibilityAction(up) {
                                        reorder.move(-1)
                                        true
                                    }
                                } else {
                                    null
                                },
                                if (reorder.index < reorder.last) {
                                    CustomAccessibilityAction(down) {
                                        reorder.move(1)
                                        true
                                    }
                                } else {
                                    null
                                },
                            )
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DragGrip(reorder)
                        Box(Modifier.clearAndSetSemantics {}) { Avatar(m.name, m.avatar, source = m.key.source) }
                        Column(Modifier.weight(1f).padding(horizontal = Spacing.sm).semantics(mergeDescendants = true) { contentDescription = description }) {
                            Text(m.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                MemberIcons(listOf(m.key to m.member.type), sources, 14.dp)
                                val status = when {
                                    m.key.isReference -> stringResource(CoreRes.string.media_link_reference)
                                    !m.followed -> stringResource(SubscriptionsRes.string.media_link_not_followed)
                                    else -> null
                                }
                                status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                            }
                        }
                        if (!m.key.isReference) {
                            if (m.followed) {
                                TextButton({ events.onUnfollow(m.key) }) { Text(stringResource(SubscriptionsRes.string.media_link_unfollow)) }
                            } else {
                                TextButton({ events.onFollow(m.key) }) { Text(stringResource(SubscriptionsRes.string.media_link_follow)) }
                            }
                        }
                        IconAction(Icons.Default.LinkOff, stringResource(SubscriptionsRes.string.media_link_unlink), { removing = m })
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_done)) } },
        dismissButton = { TextButton(onAddMember, Modifier.testTag("link-add-member")) { Text(stringResource(SubscriptionsRes.string.media_link_add_member)) } },
    )
    removing?.let { m ->
        ConfirmDialog(
            title = stringResource(SubscriptionsRes.string.media_link_unlink_title, m.name),
            text = stringResource(SubscriptionsRes.string.media_link_unlink_body),
            confirmLabel = stringResource(SubscriptionsRes.string.media_link_unlink),
            onConfirm = { events.onUnlink(m.key) },
            onDismiss = { removing = null },
        )
    }
}
