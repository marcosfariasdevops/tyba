package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MemberContinue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MemberState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MemberView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.OpensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RecentItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.cachedChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.followMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinkPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinkTotals
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.moveMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.opensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.refreshSubscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.removeFromMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.renameMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.seriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.seriesProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setMediaLinkAvatar
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setPreferredSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.unfollowMember
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.match_play_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_add_member
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_continue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_edit_members
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_follow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_gone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_member_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_member_failed_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_member_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_not_followed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_recent
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_recent_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_reference
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_reference_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_rename
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_unfollow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_unlink
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_unlink_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_unlink_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_order_down
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_order_up
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.stringResource

/** A media link's page (ADR 0071). */
@Serializable
internal data class MediaLinkRoute(val id: Long, val name: String? = null) : PushedRoute

/** The members' source icons side by side, each labelled with its source's name. */
@Composable
internal fun SourceIcons(library: Library, sources: List<String>, size: Dp = 16.dp) {
    val icons = rememberExtensionIcons(library)
    val extensions by remember { library.installedExtensions() }.collectAsState(emptyList())
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        sources.distinct().forEach { s -> ExtensionIcon(sourceLabel(s, extensions), icons[s], size, label = true) }
    }
}

private const val RECENT = "recent"

private val MemberView.tabKey: String get() = key.source + "/" + key.kind + "/" + key.refId

/**
 * A media link's page (ADR 0071 "The page"), laid out as the channel and series pages: the header (avatar, name, member chips, actions)
 * beside the content from an expanded width and its first row when narrower, a Continue row, then Recent and one tab per member.
 */
@Composable
internal fun MediaLinkScreen(library: Library, route: MediaLinkRoute, onBack: () -> Unit) {
    val loaded by remember(route.id) { library.mediaLinkPage(route.id) }.collectAsState(Unit)
    val page = loaded as? MediaLinkPage
    val link = page?.link
    val totals by remember(route.id) { library.mediaLinkTotals(route.id) }.collectAsState(null)
    val density by remember { library.density(LayoutScreen.CHANNEL) }.collectAsState(null)
    val extensions by remember { library.installedExtensions() }.collectAsState(emptyList())
    val icons = rememberExtensionIcons(library)
    val player = LocalPlayerUi.current
    val shell = LocalShell.current
    val scope = rememberCoroutineScope()
    var tabKey by rememberSaveable(route.id) { mutableStateOf(RECENT) }
    var renaming by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var addingMember by remember { mutableStateOf(false) }
    var reload by remember(route.id) { mutableIntStateOf(0) }
    val refresher = rememberActionRunner(route.id)
    val title = link?.name ?: route.name.orEmpty()
    val selected = page?.members?.firstOrNull { it.view.tabKey == tabKey }
    val refresh: () -> Unit = {
        val members = link?.followed.orEmpty()
        refresher.runIfIdle { members.forEach { library.refreshSubscription(it.source, it.creatorId) } }
        reload++
    }

    // why: only the open member's body is composed, so each member's own page is fetched when its tab is first opened
    val memberKey = selected?.view?.key
    val channel = if (selected != null && memberKey != null && memberKey.kind == SubscriptionKind.CHANNEL && !memberKey.isReference) {
        key(memberKey) {
            val info by produceState<ChannelInfo?>(null, memberKey, reload) {
                value = library.cachedChannelInfo(memberKey.source, memberKey.refId)
                value = library.channelInfo(memberKey.source, memberKey.refId, selected.view.name)
            }
            rememberChannelBody(library, memberKey.source, memberKey.refId, selected.view.name, selected.view.avatar, info)
        }
    } else {
        null
    }
    val series = if (selected != null && memberKey != null && memberKey.kind == SubscriptionKind.SERIES && !memberKey.isReference) {
        key(memberKey) {
            val info by produceState<SeriesInfo?>(null, memberKey, reload) { value = library.seriesInfo(memberKey.source, memberKey.refId) }
            rememberSeriesBody(library, memberKey.source, memberKey.refId, info, reload, selected.view.member.type)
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
                if (series == null) ViewAction(library, LayoutScreen.CHANNEL, density, width)
                if (link != null) {
                    OverflowAction { close ->
                        OverflowItem(stringResource(Res.string.media_link_rename), Icons.Default.Edit) {
                            close()
                            renaming = true
                        }
                        OverflowItem(stringResource(Res.string.media_link_edit_members), Icons.Default.Group) {
                            close()
                            editing = true
                        }
                        OverflowItem(stringResource(Res.string.media_link_add_member), Icons.Default.PersonAdd) {
                            close()
                            addingMember = true
                        }
                    }
                }
            }
            LoadingBar(page?.members?.any { it.loading } == true || channel?.state?.loading == true)
            if (loaded == null) {
                EmptyState(Icons.Default.LinkOff, stringResource(Res.string.media_link_gone))
                return@Column
            }
            val p = page ?: return@Column
            val d = density ?: return@Column
            val header: @Composable (Dp) -> Unit = { inset ->
                LinkHeader(library, p, totals?.watchedMillis ?: 0, extensions, inset, { tabKey = it }, { renaming = true }, { editing = true })
            }
            HeaderBeside(width, "link", { inset, _ -> header(inset) }) { mainWidth, beside ->
                val layout = if (series != null) gridLayout(FeedDensity.LIST, mainWidth, multiColumnList = false) else gridLayout(d, mainWidth)
                RefreshBox(refresher.busy, refresh) {
                    MediaGrid(layout) {
                        if (!beside) item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header(layout.inset) }
                        if (p.continues.isNotEmpty()) {
                            item(key = "continue", span = { GridItemSpan(maxLineSpan) }, contentType = "continue") {
                                ContinueRow(library, p.continues, layout.inset)
                            }
                        }
                        item(key = "link-tabs", span = { GridItemSpan(maxLineSpan) }, contentType = "tabs") {
                            MemberTabs(p, tabKey, layout.inset) { tabKey = it }
                        }
                        if (selected == null) {
                            recentItems(p.recent, layout, extensions, icons) { player.open(it) }
                        } else {
                            selected.error?.let { e ->
                                item(key = "member-error", span = { GridItemSpan(maxLineSpan) }) {
                                    Text(stringResource(Res.string.media_link_member_failed, e), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
                                }
                            }
                            when {
                                selected.view.key.isReference -> item(key = "member-ref", span = { GridItemSpan(maxLineSpan) }) {
                                    EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.media_link_reference_note), Modifier.heightIn(max = 320.dp))
                                }

                                channel != null -> channelBody(channel, layout, mainWidth, library, { player.open(it) }, shell.nav::openPlaylist)

                                series != null -> seriesBody(series, layout) { player.open(it) }
                            }
                        }
                    }
                }
            }
        }
    }

    val l = link
    if (renaming && l != null) {
        var name by remember { mutableStateOf(l.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(Res.string.media_link_rename)) },
            text = { OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.media_link_name)) }, singleLine = true) },
            confirmButton = {
                ConfirmButton(stringResource(Res.string.common_save), Icons.Default.Check, {
                    scope.launch { library.renameMediaLink(l.id, name) }
                    renaming = false
                }, enabled = name.isNotBlank())
            },
            dismissButton = { TextButton({ renaming = false }) { Text(stringResource(Res.string.common_cancel)) } },
        )
    }
    if (editing && l != null) EditMembersDialog(library, l, page.members, onAddMember = { addingMember = true }) { editing = false }
    if (addingMember && l != null) AddMemberPicker(library, l) { addingMember = false }
    // why: removing members down to one removes the media link, so the page has nothing left to show
    val backNow by rememberUpdatedState(onBack)
    DisposableEffect(loaded) {
        if (loaded == null) backNow()
        onDispose {}
    }
}

/** The header: avatar, name, total watch time, the member chips (each opens its tab) and the page's actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkHeader(
    library: Library,
    page: MediaLinkPage,
    watchedMillis: Long,
    extensions: List<InstalledExtension>,
    inset: Dp,
    onOpenMember: (String) -> Unit,
    onRename: () -> Unit,
    onEditMembers: () -> Unit,
) {
    val link = page.link
    val scope = rememberCoroutineScope()
    var preferring by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = inset, vertical = Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clearAndSetSemantics {}) { Avatar(link.name, link.avatar, Sizes.avatarLarge) }
            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                Text(link.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(Res.string.media_link), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (watchedMillis > 0) {
                    Text(
                        stringResource(Res.string.media_link_watched, watchTime(watchedMillis)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        FlowRow(Modifier.padding(top = Spacing.md).testTag("link-members"), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            page.members.forEach { m -> MemberChip(library, m, extensions) { onOpenMember(m.view.tabKey) } }
        }
        FlowRow(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            TextButton(onRename) { Text(stringResource(Res.string.media_link_rename)) }
            Box {
                TextButton({ picking = true }, Modifier.testTag("link-avatar")) {
                    Text(stringResource(Res.string.media_link_avatar))
                    Icon(Icons.Default.ArrowDropDown, null)
                }
                DropdownMenu(picking, { picking = false }) {
                    link.members.filter { it.avatar != null }.forEach { m ->
                        DropdownMenuItem(
                            { Text(m.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            {
                                picking = false
                                scope.launch { library.setMediaLinkAvatar(link.id, m.key) }
                            },
                            leadingIcon = { Box(Modifier.clearAndSetSemantics {}) { Avatar(m.name, m.avatar, 24.dp) } },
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
                        scope.launch { library.setPreferredSource(link.id, s) }
                    }
                }
            }
            TextButton(onEditMembers, Modifier.testTag("link-edit-members")) { Text(stringResource(Res.string.media_link_edit_members)) }
        }
    }
}

/** What a member is, in words: its name, its type and its source, and whether it is followed, on no source, or failed to load. */
@Composable
private fun memberDescription(m: MemberState, extensions: List<InstalledExtension>): String {
    val v = m.view
    val type = memberTypeLabel(v.key.kind, v.member.type)
    val base = if (v.key.isReference) {
        listOf(v.name, type, stringResource(Res.string.media_link_reference)).joinToString(", ")
    } else {
        stringResource(Res.string.media_link_member_label, v.name, type, sourceLabel(v.key.source, extensions))
    }
    return listOfNotNull(
        base,
        if (!v.followed && !v.key.isReference) stringResource(Res.string.media_link_not_followed) else null,
        m.error?.let { stringResource(Res.string.media_link_member_failed_badge) },
    ).joinToString(", ")
}

/** A member as a chip: its source and type icons and its name; tonal when followed, outlined when not, with an error mark when it failed. */
@Composable
private fun MemberChip(library: Library, m: MemberState, extensions: List<InstalledExtension>, onClick: () -> Unit) {
    val v = m.view
    val description = memberDescription(m, extensions)
    AssistChip(
        onClick = onClick,
        label = { Text(v.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.testTag("link-member").semantics { contentDescription = description },
        leadingIcon = { MemberIcons(library, listOf(v.key to v.member.type), 16.dp) },
        trailingIcon = m.error?.let { { Icon(Icons.Default.Warning, null, Modifier.size(AssistChipDefaults.IconSize), tint = MaterialTheme.colorScheme.error) } },
        colors = if (v.followed) AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.secondaryContainer) else AssistChipDefaults.assistChipColors(),
        border = if (v.followed) null else AssistChipDefaults.assistChipBorder(true),
    )
}

/** One button per series member with history (ADR 0067), labelled in its own terms: "Comic · Ch. 40 · p. 8/20". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContinueRow(library: Library, continues: List<MemberContinue>, inset: Dp) {
    val player = LocalPlayerUi.current
    Column(Modifier.padding(horizontal = inset, vertical = Spacing.xs)) {
        Text(stringResource(Res.string.media_link_continue), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(Modifier.padding(top = Spacing.xs).testTag("link-continue"), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            continues.forEach { c ->
                val item = c.next.item
                val progress by remember(c.key, item.itemId) { library.seriesProgress(c.key.source, listOf(item.itemId)) }.collectAsState(emptyMap())
                val type = c.type ?: item.type
                val label = listOfNotNull(
                    memberTypeLabel(SubscriptionKind.SERIES, type),
                    item.entry?.let { entryLabel(Terms.of(type), it.section, it.number) },
                    pageProgress(progress[item.itemId]),
                ).joinToString(" · ")
                val comic = item.type.opensIn == OpensIn.READER
                HeaderButton(if (comic) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.PlayArrow, label, { player.open(item) }, HeaderButtonStyle.TONAL)
            }
        }
    }
}

/** Recent, then one tab per member in member order, each with a small error mark when its fetch failed. */
@Composable
private fun MemberTabs(page: MediaLinkPage, selected: String, inset: Dp, onSelect: (String) -> Unit) {
    val keys = listOf(RECENT) + page.members.map { it.view.tabKey }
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
        Tab(selected == RECENT, { onSelect(RECENT) }, Modifier.height(48.dp).testTag("link-tab-recent")) { tabText(stringResource(Res.string.media_link_recent), selected == RECENT) }
        page.members.forEach { m ->
            val k = m.view.tabKey
            val failed = m.error?.let { stringResource(Res.string.media_link_member_failed_badge) }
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
    open: (PlayItem) -> Unit,
) {
    if (recent.isEmpty()) {
        item(key = "recent-empty", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(Icons.Outlined.VideoLibrary, stringResource(Res.string.media_link_recent_empty), Modifier.heightIn(max = 320.dp))
        }
    } else {
        items(recent, key = { "recent/" + it.item.source + "/" + it.item.itemId }, contentType = { "item" }) { r ->
            val item = r.item
            val play = item.toPlayItem()
            val also = r.otherCopies.map { SourceBadge(sourceLabel(it.source, extensions), icons[it.source]) }
            val actions = r.otherCopies.mapIndexed { i, copy -> ItemAction(stringResource(Res.string.match_play_on, also[i].name), Icons.Default.PlayArrow) { open(copy.toPlayItem()) } }
            val meta = listOfNotNull(creatorLine(play), item.publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ")
            MediaEntry(play, { open(play) }, layout, meta = meta, actions = actions, source = SourceBadge(sourceLabel(item.source, extensions), icons[item.source], also))
        }
    }
}

/**
 * Edit members: drag a member's grip, or use Move up and Move down, to reorder the tabs; Follow or Unfollow each one; remove one, which
 * removes the media link once one member is left (the page then closes); [onAddMember] opens Add member.
 */
@Composable
private fun EditMembersDialog(library: Library, link: MediaLinkView, states: List<MemberState>, onAddMember: () -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val extensions by remember { library.installedExtensions() }.collectAsState(emptyList())
    var removing by remember { mutableStateOf<MemberView?>(null) }
    val actions = rememberActionRunner()
    val run: (suspend () -> Unit) -> Unit = { block -> actions.run(block) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.media_link_edit_members), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("link-edit-list")) {
                actions.error?.let { Text(stringResource(Res.string.media_link_failed, it), Modifier.padding(bottom = Spacing.sm), color = MaterialTheme.colorScheme.error) }
                ReorderableItems(link.members, onCommit = { order -> run { order.forEachIndexed { i, m -> library.moveMember(link.id, m.key, i) } } }) { m, reorder ->
                    val up = stringResource(Res.string.source_order_up, m.name)
                    val down = stringResource(Res.string.source_order_down, m.name)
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
                        Box(Modifier.clearAndSetSemantics {}) { Avatar(m.name, m.avatar) }
                        Column(Modifier.weight(1f).padding(horizontal = Spacing.sm).semantics(mergeDescendants = true) { contentDescription = description }) {
                            Text(m.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                MemberIcons(library, listOf(m.key to m.member.type), 14.dp)
                                val status = when {
                                    m.key.isReference -> stringResource(Res.string.media_link_reference)
                                    !m.followed -> stringResource(Res.string.media_link_not_followed)
                                    else -> null
                                }
                                status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                            }
                        }
                        if (!m.key.isReference) {
                            if (m.followed) {
                                TextButton({ run { library.unfollowMember(link.id, m.key) } }) { Text(stringResource(Res.string.media_link_unfollow)) }
                            } else {
                                TextButton({ run { library.followMember(link.id, m.key) } }) { Text(stringResource(Res.string.media_link_follow)) }
                            }
                        }
                        IconAction(Icons.Default.LinkOff, stringResource(Res.string.media_link_unlink), { removing = m })
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_done)) } },
        dismissButton = { TextButton(onAddMember, Modifier.testTag("link-add-member")) { Text(stringResource(Res.string.media_link_add_member)) } },
    )
    removing?.let { m ->
        ConfirmDialog(
            title = stringResource(Res.string.media_link_unlink_title, m.name),
            text = stringResource(Res.string.media_link_unlink_body),
            confirmLabel = stringResource(Res.string.media_link_unlink),
            onConfirm = { run { library.removeFromMediaLink(link.id, m.key) } },
            onDismiss = { removing = null },
        )
    }
}
