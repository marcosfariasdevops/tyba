package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.eventAtMillis
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dayLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_dates
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_entry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_group
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_older
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_scope
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_older
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_older_days
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_older_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_open_first
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_show
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_collapsed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_expanded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The id one Inbox group goes by in the list's keys and in the saved set of open groups. */
internal val InboxGroupKey.id: String
    get() = when (this) {
        is InboxGroupKey.Series -> "series/${work.source}/${work.seriesId}"
        is InboxGroupKey.Publisher -> "publisher/$subSource/$subCreatorId"
    }

/** What the Inbox list hands back: an entry opened or marked seen, and the acts on a whole group. */
@Immutable
internal class InboxEvents(
    /** Opens or closes the group of this id. */
    val onToggle: (String) -> Unit,
    val onOpen: (InboxEvent) -> Unit,
    val onSeen: (InboxEvent) -> Unit,
    /** Opens the first pending entry of a group, in the work's order. */
    val onOpenFirst: (InboxGroup) -> Unit,
    val onGroupSeen: (InboxGroup) -> Unit,
    /** Asks how old a group's entries must be to be marked seen; null asks for every listed group. */
    val onOlder: (InboxGroup?) -> Unit,
    val onAllSeen: () -> Unit,
)

/** The rows the Inbox list draws: the acts on the whole list, then each group and, while it is open, its entries. */
private sealed interface InboxRow {
    val key: String

    data object Acts : InboxRow {
        override val key: String get() = "acts"
    }

    data class Head(val group: InboxGroup, val open: Boolean) : InboxRow {
        override val key: String get() = group.key.id
    }

    data class Entry(val group: InboxGroup, val event: InboxEvent) : InboxRow {
        override val key: String get() = "${group.key.id}/${event.source}/${event.itemId}"
    }
}

/** How many rows of placeholders the Inbox shows while its groups load. */
private const val SKELETON_ROWS = 8

/**
 * The Feed's Inbox (docs/ui.md): the pending groups, each opening onto its entries. [groups] is null while they load, which shows row
 * skeletons; an empty list draws [empty]. [entries] is read only for the groups in [expanded]. [scope] names what narrows the list, for the
 * act that marks all of it seen; null when nothing does. The acts on the whole list wait until it is [settled].
 */
@Composable
internal fun InboxList(
    groups: List<InboxGroup>?,
    state: LazyListState,
    expanded: List<String>,
    scope: String?,
    settled: Boolean,
    events: InboxEvents,
    entries: (InboxGroupKey) -> Flow<List<InboxEvent>>,
    subscriptions: List<Subscription>,
    art: WorkArt,
    today: LocalDate,
    zone: TimeZone,
    empty: @Composable () -> Unit,
) {
    if (groups == null) {
        InboxSkeleton()
        return
    }
    if (groups.isEmpty()) {
        empty()
        return
    }
    val open = groups.filter { it.key.id in expanded }
    val loaded = open.associate { group ->
        group.key.id to key(group.key.id) {
            val flow = remember { entries(group.key) }
            val listed: List<InboxEvent>? by flow.collectAsStateWithLifecycle(null)
            listed
        }
    }
    var placed by remember { mutableStateOf(false) }
    // why: a list drawn without the entries of its open groups is shorter than the place it was left at, and would forget it
    if (!placed && loaded.values.any { it == null }) {
        InboxSkeleton()
        return
    }
    SideEffect(Unit) { placed = true }
    val rows = buildList<InboxRow> {
        add(InboxRow.Acts)
        groups.forEach { group ->
            val listed = loaded[group.key.id]
            add(InboxRow.Head(group, group.key.id in loaded))
            listed?.forEach { add(InboxRow.Entry(group, it)) }
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = Sizes.formMax).fillMaxSize().testTag("feed-inbox-list"), state) {
            items(rows, key = { it.key }, contentType = { it::class }) { row ->
                when (row) {
                    InboxRow.Acts -> ListActs(scope, settled, groups.any { hasOlder(it.oldestPendingAtMillis, today, zone) }, events)
                    is InboxRow.Head -> GroupRow(row, subscriptions, art, today, zone, events)
                    is InboxRow.Entry -> EntryRow(row.event, today, zone, events)
                }
            }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

@Composable
private fun InboxSkeleton() {
    val shown = rememberSkeletonDelay()
    Column(Modifier.fillMaxSize()) {
        if (shown.value) repeat(SKELETON_ROWS) { SkeletonRow(shape = CardShape.SQUARE) }
    }
}

/** The acts on every listed group, naming the [scope] they reach when a search or a filter narrows the list; off until the list follows that name ([settled]). */
@Composable
private fun ListActs(scope: String?, settled: Boolean, older: Boolean, events: InboxEvents) {
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), horizontalArrangement = Arrangement.End, itemVerticalAlignment = Alignment.CenterVertically) {
        TextButton({ events.onOlder(null) }, Modifier.testTag("feed-inbox-older-than"), enabled = older && settled) { Text(stringResource(Res.string.feed_inbox_mark_older)) }
        TextButton(events.onAllSeen, Modifier.testTag("feed-inbox-mark-all"), enabled = settled, contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
            Icon(Icons.Default.DoneAll, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(if (scope == null) stringResource(Res.string.feed_inbox_mark_all) else stringResource(Res.string.feed_inbox_mark_scope, scope), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Moves keyboard focus off a row that is about to leave the list, or it would fall back to the start of the window. [held] says whether the
 * row's own button has the focus; a tap leaves the focus alone.
 */
private class RowFocus(private val manager: FocusManager) {
    var held = false

    fun leave(up: Boolean = false) {
        if (!held) return
        val first = if (up) FocusDirection.Up else FocusDirection.Down
        val second = if (up) FocusDirection.Down else FocusDirection.Up
        if (!manager.moveFocus(first)) manager.moveFocus(second)
    }
}

@Composable
private fun GroupRow(row: InboxRow.Head, subscriptions: List<Subscription>, art: WorkArt, today: LocalDate, zone: TimeZone, events: InboxEvents) {
    val group = row.group
    val (source, creatorId) = when (val k = group.key) {
        is InboxGroupKey.Publisher -> k.subSource to k.subCreatorId
        is InboxGroupKey.Series -> k.work.source to k.work.seriesId
    }
    val type = group.contentTypes.firstOrNull() ?: ContentType.VIDEO
    val blurred = group.visibility != ContentVisibility.SHOW
    val expansion = stringResource(if (row.open) CoreRes.string.common_expanded else CoreRes.string.common_collapsed)
    val action = stringResource(if (row.open) Res.string.feed_inbox_hide else Res.string.feed_inbox_show)
    val manager = LocalFocusManager.current
    val focus = remember(manager) { RowFocus(manager) }
    val nav = LocalShell.current.nav
    val follow = subscriptions.firstOrNull { SubKey(it.source, it.creatorId) in group.follows }
    val work = group.key is InboxGroupKey.Series || follow?.kind == SubscriptionKind.SERIES
    val menu: @Composable (close: () -> Unit) -> Unit = { close ->
        OverflowItem(stringResource(Res.string.feed_inbox_open_first), Icons.Default.PlayArrow) {
            close()
            events.onOpenFirst(group)
        }
        OverflowItem(stringResource(Res.string.feed_inbox_mark_group), Icons.Default.DoneAll) {
            // why: an open group's entries leave with it, so the row above is the one that stays
            focus.leave(up = row.open)
            close()
            events.onGroupSeen(group)
        }
        OverflowItem(stringResource(Res.string.feed_inbox_mark_older), Icons.Default.History, enabled = hasOlder(group.oldestPendingAtMillis, today, zone)) {
            close()
            events.onOlder(group)
        }
        OverflowItem(stringResource(if (work) CoreRes.string.series_open else CoreRes.string.channel_open), Icons.AutoMirrored.Filled.ArrowForward) {
            close()
            when {
                group.key is InboxGroupKey.Series -> nav.openSeries(SeriesRoute(source, creatorId, group.title, art.poster(source, creatorId)))
                follow != null -> nav.openSubscription(follow)
                else -> nav.openChannel(ChannelRoute(source, creatorId, group.title))
            }
        }
    }
    ContextMenuBox({ close -> menu(close) }) { contextMenu ->
        ListItem(
            headlineContent = { GatedTitle(group.title, blurred) },
            supportingContent = {
                Column {
                    // why: a group of several families wraps, so its count is never squeezed out
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), itemVerticalAlignment = Alignment.CenterVertically) {
                        FeedKind.entries.filter { it in group.families }.forEach { FamilyTag(it) }
                        Text(pluralStringResource(Res.plurals.feed_highlight_new, group.pendingCount, group.pendingCount), maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                    val newest = rememberDateLabel(group.newestAtMillis, today, zone)
                    val oldest = rememberDateLabel(group.oldestPendingAtMillis, today, zone)
                    Text(if (newest == oldest) newest else stringResource(Res.string.feed_inbox_dates, newest, oldest))
                }
            },
            leadingContent = {
                when {
                    group.key is InboxGroupKey.Series -> Thumbnail(
                        listOfNotNull(art.poster(source, creatorId)),
                        type,
                        Modifier.width(Sizes.avatar),
                        aspect = cardShape(type, ItemKind.SERIES).aspect,
                        shape = MaterialTheme.shapes.small,
                        itemSource = source,
                        decorative = true,
                        blurred = blurred,
                    )

                    // why: an avatar or its initial would name the channel the title masks
                    blurred -> Box(Modifier.size(Sizes.avatar).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))

                    else -> Avatar(group.title, follow?.avatar, Sizes.avatar, source = source)
                }
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (row.open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                    Box(Modifier.testTag("feed-inbox-menu-${group.key.id}").onFocusChanged { focus.held = it.hasFocus }) { OverflowAction { close -> menu(close) } }
                }
            },
            // why: the arrow has no name, so the row itself says whether it is open and what a tap does
            modifier = contextMenu.clickable(onClickLabel = action, role = Role.Button) { events.onToggle(group.key.id) }
                .semantics { stateDescription = expansion }.testTag("feed-inbox-group-${group.key.id}"),
        )
    }
}

/** The media family of a group's entries, as an icon with its name. */
@Composable
private fun FamilyTag(family: FeedKind) = Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
    Icon(family.itemIcon, null, Modifier.size(16.dp))
    Text(stringResource(family.itemLabel), style = MaterialTheme.typography.labelLarge)
}

@Composable
private fun EntryRow(event: InboxEvent, today: LocalDate, zone: TimeZone, events: InboxEvents) {
    val blurred = LocalContentGate.current.visibility(event) != ContentVisibility.SHOW
    val shape = cardShape(event.type, event.itemKind)
    val manager = LocalFocusManager.current
    val focus = remember(manager) { RowFocus(manager) }
    ListItem(
        headlineContent = { GatedTitle(event.title, blurred) },
        supportingContent = { Text(rememberDateLabel(event.eventAtMillis, today, zone)) },
        leadingContent = {
            Thumbnail(
                listOfNotNull(event.thumbnail),
                event.type,
                Modifier.width(if (shape == CardShape.LANDSCAPE) 80.dp else Sizes.avatar),
                shape = MaterialTheme.shapes.small,
                aspect = shape.aspect,
                itemSource = event.source,
                decorative = true,
                blurred = blurred,
            )
        },
        trailingContent = {
            IconAction(
                Icons.Default.Done,
                stringResource(Res.string.feed_inbox_mark_entry),
                {
                    focus.leave()
                    events.onSeen(event)
                },
                Modifier.testTag("feed-inbox-seen-${event.source}/${event.itemId}").onFocusChanged { focus.held = it.hasFocus },
            )
        },
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { events.onOpen(event) }.padding(start = Spacing.xl),
    )
}

/** A row's title, masked and blurred like a media card's while the content gate blurs what it names. */
@Composable
private fun GatedTitle(title: String, blurred: Boolean) {
    if (!blurred) {
        Text(title)
        return
    }
    val label = stringResource(CoreRes.string.sfw_blurred)
    Text(title.masked(), Modifier.clearAndSetSemantics { contentDescription = label }.sfwBlur(true))
}

@Composable
private fun rememberDateLabel(millis: Long, today: LocalDate, zone: TimeZone): String = dayLabel(remember(millis, today, zone) { groupByDay(listOf(millis), today, zone) { it }.first().first })

/** The ages the "older than" dialog offers, in days. */
private val OLDER_THAN_DAYS = listOf(1, 7, 30, 90, 365)

/** The start of the day [days] before [today]: what came out before it is older than that. */
internal fun olderThanCutoff(days: Int, today: LocalDate, zone: TimeZone): Long = today.minus(days, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds()

private fun hasOlder(oldestMillis: Long, today: LocalDate, zone: TimeZone): Boolean = oldestMillis < olderThanCutoff(OLDER_THAN_DAYS.first(), today, zone)

/**
 * Asks how old the entries of [scope] (a group's title or what narrows the list; null for the whole Inbox) must be to be marked seen, and
 * hands the time they must be older than to [onPick]. It offers only the ages that reach [oldestMillis], the oldest of them.
 */
@Composable
internal fun OlderThanDialog(scope: String?, oldestMillis: Long, today: LocalDate, zone: TimeZone, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    AdaptiveDialog(
        title = stringResource(Res.string.feed_inbox_older_title),
        onDismiss = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
        tag = "feed-inbox-older-dialog",
        header = { if (scope != null) Text(scope, maxLines = 2, overflow = TextOverflow.Ellipsis) },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            OLDER_THAN_DAYS.map { it to olderThanCutoff(it, today, zone) }.filter { (_, cutoff) -> oldestMillis < cutoff }.forEach { (days, cutoff) ->
                TextButton(
                    {
                        onDismiss()
                        onPick(cutoff)
                    },
                    Modifier.fillMaxWidth().testTag("feed-inbox-older-$days"),
                ) { Text(pluralStringResource(Res.plurals.feed_inbox_older_days, days, days), Modifier.fillMaxWidth()) }
            }
        }
    }
}

/** The way to the entries older than Recent's window: a line saying how many groups, [count], hold some in the Inbox. */
@Composable
internal fun OlderInboxLink(count: Int, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onOpen, modifier.testTag("feed-inbox-older"), contentPadding = ButtonDefaults.TextButtonWithIconContentPadding) {
        Icon(Icons.Default.Inbox, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(pluralStringResource(Res.plurals.feed_inbox_older, count, count))
    }
}
