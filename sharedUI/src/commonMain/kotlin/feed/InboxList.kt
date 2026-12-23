package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_older
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_older_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_scope
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_older
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_older_days
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_older_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_works
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_works_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The id one Inbox group goes by in the list's keys and in the saved state of the opened cards. */
internal val InboxGroupKey.id: String
    get() = when (this) {
        is InboxGroupKey.Series -> "series/${work.source}/${work.seriesId}"
        is InboxGroupKey.Publisher -> "publisher/$subSource/$subCreatorId"
    }

/** What the Inbox list hands back: an entry opened or marked seen, and the acts on a whole work. */
@Immutable
internal class InboxEvents(
    val onOpen: (InboxEvent) -> Unit,
    val onSeen: (InboxEvent) -> Unit,
    val onGroupSeen: (InboxGroup) -> Unit,
    /** Asks how old a group's entries must be to be marked seen; null asks for every listed group. */
    val onOlder: (InboxGroup?) -> Unit,
    val onAllSeen: () -> Unit,
)

/** The narrowest a card gets before the list drops a column: the button beside a cover still holds "Watch episode 12". */
private val CARD_MIN_WIDTH = 304.dp

/** How many cards wait for their entries before the list is first drawn: a screenful on a wide window. */
private const val FIRST_CARDS = 12

/** How many lines of placeholders the Inbox shows while its groups load. */
private const val SKELETON_LINES = 3

private fun cardGap(margin: Dp): Dp = if (margin < Spacing.xl) Spacing.md else Spacing.lg

/** How many cards fit side by side in [width], the list's own; larger text asks for wider cards, up to half as wide again. */
internal fun inboxColumns(width: Dp, margin: Dp, fontScale: Float): Int {
    val gap = cardGap(margin)
    return ((width - margin * 2 + gap) / (CARD_MIN_WIDTH * fontScale.coerceIn(1f, 1.5f) + gap)).toInt().coerceAtLeast(1)
}

/**
 * The Feed's Inbox (docs/ui.md): a card per work or channel with something new, in as many columns as [width] holds. [pending] is null while they
 * load, which shows card skeletons; an empty list draws [empty]. [opened] holds how many entries each opened card lists, by its group's id, and
 * [onShow] changes it, null for closed. [scope] names what narrows the list, for the act that marks all of it seen; null when nothing does. The
 * acts on the whole list wait until it is [settled].
 */
@Composable
internal fun InboxList(
    pending: List<InboxGroup>?,
    state: LazyGridState,
    width: Dp,
    opened: Map<String, Int>,
    onShow: (id: String, shown: Int?) -> Unit,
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
    val groups = heldInPlace(pending, scope)
    if (groups != null && groups.isEmpty()) {
        empty()
        return
    }
    val margin = LocalShell.current.window.windowMargin
    val columns = inboxColumns(width, margin, LocalDensity.current.fontScale)
    // why: kept for the whole list, so a card scrolled back into view has its rows at once
    val loaded = remember { mutableStateMapOf<String, List<InboxEvent>>() }
    var placed by remember { mutableStateOf(false) }
    // why: a list drawn before its cards have their rows is shorter than the place it was left at, and would forget it
    if (!placed) {
        val from = (state.firstVisibleItemIndex - 1).coerceAtLeast(0)
        val first = groups?.drop(from)?.take(FIRST_CARDS)
        first?.forEach { key(it.key.id) { LoadEntries(it.key, entries, loaded) } }
        if (first == null || first.any { it.key.id !in loaded }) {
            InboxSkeleton(columns, margin)
            return
        }
        SideEffect(Unit) { placed = true }
    }
    val waiting = rememberSkeletonDelay()
    val stops = remember { mutableMapOf<String, FocusRequester>() }
    val manager = LocalFocusManager.current
    val lines = remember(groups, columns) { groups.orEmpty().chunked(columns).map { if (columns == 1) LineRoom() else lineRoom(it) } }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.fillMaxSize().testTag("feed-inbox-list"),
            state,
            contentPadding = PaddingValues(horizontal = margin),
            horizontalArrangement = Arrangement.spacedBy(cardGap(margin)),
        ) {
            item(key = "acts", span = { GridItemSpan(maxLineSpan) }, contentType = "acts") {
                ListActs(groups.orEmpty().size, scope, settled, groups.orEmpty().any { hasOlder(it.oldestPendingAtMillis, today, zone) }, events)
            }
            itemsIndexed(groups.orEmpty(), key = { _, group -> group.key.id }, contentType = { _, _ -> "work" }) { i, group ->
                val id = group.key.id
                LoadEntries(group.key, entries, loaded)
                val beside by rememberUpdatedState(listOfNotNull(groups?.getOrNull(i + 1), groups?.getOrNull(i - 1)).map { it.key.id })
                val focus = remember(id) {
                    CardFocus(stops.getOrPut(id) { FocusRequester() }) {
                        val next = beside.firstOrNull { key -> state.layoutInfo.visibleItemsInfo.any { it.key == key } }
                        if (next == null) manager.moveFocus(FocusDirection.Previous) else stops[next]?.requestFocus()
                    }
                }
                InboxCard(
                    group = group,
                    // why: a work leaves a moment after its last entry does, and until then it counts what its group says
                    entries = loaded[id]?.ifEmpty { null },
                    shown = opened[id],
                    room = lines[i / columns],
                    follow = remember(subscriptions, group.follows) { subscriptions.followOf(group) },
                    art = art,
                    today = today,
                    zone = zone,
                    focus = focus,
                    events = events,
                    onShow = { shown ->
                        // why: closing a long card from its end would leave the reader among the works after it
                        val above = state.layoutInfo.visibleItemsInfo.any { it.key == id && it.offset.y < 0 }
                        if (shown == null && above) state.requestScrollToItem(i + 1)
                        onShow(id, shown)
                    },
                    waiting = waiting,
                    modifier = Modifier.padding(bottom = cardGap(margin)),
                )
            }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/**
 * [pending] with each work at the place its newest entry gave it while the list is on screen under one [scope]. Marking that entry seen would
 * otherwise send the card down the list and put another work's check under the pointer; a newer entry still brings it up.
 */
@Composable
private fun heldInPlace(pending: List<InboxGroup>?, scope: String?): List<InboxGroup>? {
    val newest = remember(scope) { HashMap<String, Long>() }
    return remember(pending, newest) {
        pending?.onEach { newest[it.key.id] = maxOf(newest[it.key.id] ?: Long.MIN_VALUE, it.newestAtMillis) }?.sortedByDescending { newest[it.key.id] }
    }
}

/** Keeps [into] at the pending entries of [group] while it is on screen. */
@Composable
private fun LoadEntries(group: InboxGroupKey, entries: (InboxGroupKey) -> Flow<List<InboxEvent>>, into: MutableMap<String, List<InboxEvent>>) {
    val flow = remember(group) { entries(group) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(flow, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // why: a work whose last entry was just marked seen leaves with the next list of groups; until then it keeps the rows it had
            flow.collect { if (it.isNotEmpty() || group.id !in into) into[group.id] = it }
        }
    }
}

@Composable
private fun InboxSkeleton(columns: Int, margin: Dp) {
    val shown = rememberSkeletonDelay()
    if (!shown.value) return
    LazyVerticalGrid(
        GridCells.Fixed(columns),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = margin),
        horizontalArrangement = Arrangement.spacedBy(cardGap(margin)),
        userScrollEnabled = false,
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.height(ACTS_HEIGHT), Alignment.CenterStart) { SkeletonLines(MaterialTheme.typography.titleSmall, Modifier.width(CARD_MIN_WIDTH), 0.5f) }
        }
        items(columns * SKELETON_LINES) { InboxCardSkeleton(Modifier.padding(bottom = cardGap(margin))) }
    }
}

private val ACTS_HEIGHT = 52.dp

/**
 * How many works are listed, and the acts on all of them, naming the [scope] they reach when a search or a filter narrows the list; off until the
 * list follows that name ([settled]).
 */
@Composable
private fun ListActs(works: Int, scope: String?, settled: Boolean, older: Boolean, events: InboxEvents) {
    val wide = LocalShell.current.window.atLeastMedium
    FlowRow(Modifier.fillMaxWidth().heightIn(min = ACTS_HEIGHT), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Text(
            pluralStringResource(if (wide) Res.plurals.feed_inbox_works_new else Res.plurals.feed_inbox_works, works, works),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        // why: a text button pads its label, so this puts the end of the last one on the window's margin
        FlowRow(Modifier.offset(x = ButtonDefaults.TextButtonContentPadding.calculateEndPadding(LocalLayoutDirection.current)), Arrangement.End, itemVerticalAlignment = Alignment.CenterVertically) {
            TextButton({ events.onOlder(null) }, Modifier.testTag("feed-inbox-older-than"), enabled = older && settled) {
                Text(stringResource(if (wide) Res.string.feed_inbox_mark_older else Res.string.feed_inbox_mark_older_short))
            }
            TextButton(events.onAllSeen, Modifier.testTag("feed-inbox-mark-all"), enabled = settled) {
                Text(if (scope == null) stringResource(Res.string.feed_inbox_mark_all) else stringResource(Res.string.feed_inbox_mark_scope, scope), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The ages the "older than" dialog offers, in days. */
private val OLDER_THAN_DAYS = listOf(1, 7, 30, 90, 365)

/** The start of the day [days] before [today]: what came out before it is older than that. */
internal fun olderThanCutoff(days: Int, today: LocalDate, zone: TimeZone): Long = today.minus(days, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds()

internal fun hasOlder(oldestMillis: Long, today: LocalDate, zone: TimeZone): Boolean = oldestMillis < olderThanCutoff(OLDER_THAN_DAYS.first(), today, zone)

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
