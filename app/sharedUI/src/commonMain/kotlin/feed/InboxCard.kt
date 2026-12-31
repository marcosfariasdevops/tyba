package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.seriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiMark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiMarked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CardText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ThumbnailSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dayLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCardText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberWorkText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_counts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_less
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_entry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_group
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_mark_older
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_oldest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_open_oldest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_play
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_play_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_play_episode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_play_newest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_play_track
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_read_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_read_newest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_read_volume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_watch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_watch_episode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_watch_newest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_collapsed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_expanded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How many entries a card lists until it is opened. */
internal const val FIRST_ENTRIES = 2

/** How many entries a card opens at a time: its rows are one item of the grid, so a channel with hundreds pending would stall the list if all came at once. */
internal const val ENTRY_STEP = 50

private val PORTRAIT_WIDTH = 88.dp
private val PORTRAIT_HEIGHT = 132.dp
private val SQUARE_SIZE = 112.dp
private val ROW_HEIGHT = 48.dp

/** What a card keeps free where it holds less than its neighbours, so the cards of one line end level while no text wraps; a single column keeps nothing free. */
internal data class LineRoom(val header: Dp = 0.dp, val rows: Int = 0, val more: Boolean = false)

/** The room of the cards of [line], side by side. */
internal fun lineRoom(line: List<InboxGroup>): LineRoom = LineRoom(PORTRAIT_HEIGHT, line.maxOf { minOf(FIRST_ENTRIES, it.pendingCount) }, line.any { it.pendingCount > FIRST_ENTRIES })

/** Where keyboard focus goes when a card leaves the list: [requester] is this card's own stop, [leave] moves to a neighbour's. */
@Stable
internal class CardFocus(val requester: FocusRequester, val leave: () -> Unit)

/**
 * One work of the Inbox (docs/ui.md): its cover, title, media families and count of new entries, a button that opens the first listed entry, the
 * first entries with a check each and the way to the rest. A tap on the header opens the work's page. [entries] is null while they load, which
 * leaves their rows free. [shown] is how many of them an opened card lists, null while it is closed; [onShow] changes it.
 */
@Composable
internal fun InboxCard(
    group: InboxGroup,
    entries: List<InboxEvent>?,
    shown: Int?,
    room: LineRoom,
    follow: Subscription?,
    art: WorkArt,
    today: LocalDate,
    zone: TimeZone,
    focus: CardFocus,
    events: InboxEvents,
    onShow: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = entries?.size ?: group.pendingCount
    val rows = entries?.take(shown ?: FIRST_ENTRIES)
    // why: an opened card scrolled back into view keeps its height until its rows are read, or the list would jump
    val reserved = minOf(shown ?: FIRST_ENTRIES, count)
    val waiting = entries == null && rememberSkeletonDelay().value
    val shape = MaterialTheme.shapes.large
    val open = pageOpener(group, follow, art)
    val held = remember { HeldFocus() }
    val menu: @Composable (close: () -> Unit) -> Unit = { close ->
        CardMenu(group, entries, today, zone, events, open, close) {
            if (held.held) focus.leave()
            events.onGroupSeen(group)
        }
    }
    ContextMenuBox({ close -> menu(close) }, modifier) { contextMenu ->
        Card(
            contextMenu.fillMaxWidth().contrastOutline(shape).semantics { isTraversalGroup = true }.testTag("feed-inbox-group-${group.key.id}"),
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface),
        ) {
            Box {
                CardHeader(group, count, entries, room.header, follow, art, open, events, waiting)
                Box(Modifier.align(Alignment.TopEnd).padding(top = Spacing.xs).testTag("feed-inbox-menu-${group.key.id}").focusRequester(focus.requester).onFocusChanged { held.held = it.hasFocus }) {
                    OverflowAction { close -> menu(close) }
                }
            }
            if (rows == null) {
                repeat(reserved) { EntrySkeleton(waiting) }
            } else {
                val sections = remember(entries) { entries.distinctBy { it.entry?.section }.size > 1 }
                rows.forEachIndexed { i, event ->
                    key(event.source, event.itemId) {
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = Spacing.lg), color = MaterialTheme.colorScheme.outlineVariant)
                        EntryRow(event, sections, today, zone, events, last = i == rows.lastIndex, onCardLeave = focus.leave.takeIf { entries.size == 1 })
                    }
                }
            }
            repeat((room.rows - reserved).coerceAtLeast(0)) { Spacer(Modifier.height(ROW_HEIGHT)) }
            when {
                count > FIRST_ENTRIES -> CardFoot(group, count, rows, shown, today, zone, onShow)
                room.more -> Spacer(Modifier.height(ROW_HEIGHT))
                else -> Spacer(Modifier.height(Spacing.sm))
            }
        }
    }
}

/** Opens the page of [group]'s work or channel, and says what that is called. */
private class PageOpener(val label: StringResource, val open: () -> Unit)

@Composable
private fun pageOpener(group: InboxGroup, follow: Subscription?, art: WorkArt): PageOpener {
    val nav = LocalShell.current.nav
    return when (val k = group.key) {
        is InboxGroupKey.Series -> PageOpener(CoreRes.string.series_open) { nav.openSeries(SeriesRoute(k.work.source, k.work.seriesId, group.title, art.poster(k.work.source, k.work.seriesId))) }
        is InboxGroupKey.Publisher if follow != null -> PageOpener(if (follow.kind == SubscriptionKind.SERIES) CoreRes.string.series_open else CoreRes.string.channel_open) { nav.openSubscription(follow) }
        is InboxGroupKey.Publisher -> PageOpener(CoreRes.string.channel_open) { nav.openChannel(ChannelRoute(k.subSource, k.subCreatorId, group.title)) }
    }
}

@Composable
private fun CardMenu(group: InboxGroup, entries: List<InboxEvent>?, today: LocalDate, zone: TimeZone, events: InboxEvents, page: PageOpener, close: () -> Unit, onSeen: () -> Unit) {
    // why: a series opens in reading order from its button; a channel's button opens its newest entry, so the oldest is here
    val oldest = entries?.lastOrNull()?.takeIf { group.key is InboxGroupKey.Publisher && entries.size > 1 }
    if (oldest != null) {
        OverflowItem(stringResource(Res.string.feed_inbox_open_oldest), oldest.type.verb.icon) {
            close()
            events.onOpen(oldest)
        }
    }
    OverflowItem(pluralStringResource(Res.plurals.feed_inbox_mark_group, group.pendingCount, group.pendingCount), Icons.Default.DoneAll) {
        close()
        onSeen()
    }
    OverflowItem(stringResource(Res.string.feed_inbox_mark_older), Icons.Default.History, enabled = hasOlder(group.oldestPendingAtMillis, today, zone)) {
        close()
        events.onOlder(group)
    }
    OverflowItem(stringResource(page.label), Icons.AutoMirrored.Filled.ArrowForward) {
        close()
        page.open()
    }
}

@Composable
private fun CardHeader(group: InboxGroup, count: Int, entries: List<InboxEvent>?, room: Dp, follow: Subscription?, art: WorkArt, page: PageOpener, events: InboxEvents, waiting: Boolean) {
    val blurred = group.visibility != ContentVisibility.SHOW
    val key = group.key
    val type = group.mainType
    val name = if (key is InboxGroupKey.Series) {
        val poster = art.poster(key.work.source, key.work.seriesId)
        val work = entries?.let { all -> (all.firstOrNull { it.contentRating != null } ?: all.firstOrNull())?.seriesInfo(poster) } ?: WorkInfo(type, poster)
        rememberWorkText(key.work.source, key.work.seriesId, group.title, work, visible = !blurred)
    } else {
        CardText(group.title)
    }
    val cover = coverShape(group.key, type)
    val height = if (cover == CardShape.PORTRAIT) PORTRAIT_HEIGHT else SQUARE_SIZE
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(page.label), role = Role.Button, onClick = page.open).testTag("feed-inbox-work-${group.key.id}")
            .padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg, bottom = Spacing.xs).heightIn(min = room),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        CardCover(group, type, cover, entries, blurred, follow, art)
        Column(Modifier.weight(1f).heightIn(min = height), verticalArrangement = Arrangement.SpaceBetween) {
            // why: the menu button lies over the end of these lines
            Column(Modifier.padding(end = Spacing.xxl, bottom = Spacing.xs)) {
                GatedTitle(name.title, blurred, MaterialTheme.typography.titleMedium)
                val families = FeedKind.entries.filter { it in group.families }.map { stringResource(it.itemLabel) }.joinToString(", ")
                Box(Modifier.padding(top = 2.dp)) {
                    AiMarked(name.translated, spoken = true) {
                        Text(
                            stringResource(Res.string.feed_highlight_counts, families, pluralStringResource(Res.plurals.feed_highlight_new, count, count)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val first = entries?.firstOrNull()
            if (first != null) {
                OpenButton(first, newest = group.key is InboxGroupKey.Publisher && count > 1, Modifier.testTag("feed-inbox-open-${group.key.id}")) { events.onOpen(first) }
            } else {
                Box(Modifier.fillMaxWidth().height(ROW_HEIGHT)) { if (waiting) SkeletonBlock(Modifier.matchParentSize(), CircleShape) }
            }
        }
    }
}

/** The type that stands for a group of several: the first in the media chips' order, so a channel with videos looks like one. */
private val InboxGroup.mainType: ContentType get() = contentTypes.minByOrNull { it.ordinal } ?: ContentType.VIDEO

/** The shape of a group's cover; null for a channel of videos, which has a picture of its own and no cover. */
private fun coverShape(key: InboxGroupKey, type: ContentType): CardShape? = when {
    key is InboxGroupKey.Series -> cardShape(type, ItemKind.SERIES)
    type == ContentType.VIDEO || type == ContentType.LIVE -> null
    else -> cardShape(type)
}

/**
 * The images a card tries for its cover, in order: a series' poster or a podcast's [picture] before the thumbnail of its first entry, and for
 * anything else the entry's before the channel's. An entry the content gate blurs lends its thumbnail only to a card that is [blurred] too.
 */
internal fun inboxCovers(key: InboxGroupKey, type: ContentType, picture: String?, entries: List<InboxEvent>, blurred: Boolean, shows: (InboxEvent) -> Boolean): List<String> {
    val own = entries.firstOrNull { blurred || shows(it) }?.thumbnail
    return (if (key is InboxGroupKey.Series || type == ContentType.PODCAST) listOf(picture, own) else listOf(own, picture)).filterNotNull().distinct()
}

@Composable
private fun CardCover(group: InboxGroup, type: ContentType, cover: CardShape?, entries: List<InboxEvent>?, blurred: Boolean, follow: Subscription?, art: WorkArt) {
    val (source, id) = when (val k = group.key) {
        is InboxGroupKey.Publisher -> k.subSource to k.subCreatorId
        is InboxGroupKey.Series -> k.work.source to k.work.seriesId
    }
    if (cover == null) {
        // why: an avatar or its initial would name the channel the title masks
        if (blurred) Box(Modifier.size(PORTRAIT_WIDTH).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) else Avatar(group.title, follow?.avatar, size = PORTRAIT_WIDTH, source = source)
        return
    }
    val size = Modifier.width(if (cover == CardShape.PORTRAIT) PORTRAIT_WIDTH else SQUARE_SIZE)
    val picture = if (group.key is InboxGroupKey.Series) art.poster(source, id) else follow?.avatar
    if (entries == null && picture == null) {
        ThumbnailSkeleton(MaterialTheme.shapes.medium, size, cover.aspect)
        return
    }
    val gate = LocalContentGate.current
    val candidates = remember(group.key, type, picture, entries, blurred, gate) { inboxCovers(group.key, type, picture, entries.orEmpty(), blurred) { gate.visibility(it) == ContentVisibility.SHOW } }
    Thumbnail(candidates, type, size, aspect = cover.aspect, itemSource = source, decorative = true, pinned = art.cover(source, id), blurred = blurred, typeBadge = false)
}

/** What opening an entry of a type is called, and its icon: alone, for the newest of several, and for a numbered entry. */
private class Verb(val alone: StringResource, val newest: StringResource, val numbered: StringResource, val reads: Boolean = false) {
    val icon get() = if (reads) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.PlayArrow
}

private val ContentType.verb: Verb
    get() = when (this) {
        ContentType.VIDEO, ContentType.LIVE -> Verb(Res.string.feed_inbox_watch, Res.string.feed_inbox_watch_newest, Res.string.feed_inbox_watch_episode)
        ContentType.COMIC, ContentType.BOOK -> Verb(Res.string.feed_inbox_read, Res.string.feed_inbox_read_newest, Res.string.feed_inbox_read_chapter, reads = true)
        ContentType.PODCAST -> Verb(Res.string.feed_inbox_play, Res.string.feed_inbox_play_newest, Res.string.feed_inbox_play_episode)
        ContentType.AUDIOBOOK -> Verb(Res.string.feed_inbox_play, Res.string.feed_inbox_play_newest, Res.string.feed_inbox_play_chapter)
        ContentType.MUSIC -> Verb(Res.string.feed_inbox_play, Res.string.feed_inbox_play_newest, Res.string.feed_inbox_play_track)
    }

/** The card's button, which opens [event], the first entry it lists, and names it: by its number in a series, else as the [newest] of several. */
@Composable
private fun OpenButton(event: InboxEvent, newest: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val verb = event.type.verb
    val number = event.entry?.number
    val volume = event.entry?.section
    val blurred = isBlurred(event)
    val label = when {
        blurred -> stringResource(verb.alone)
        number != null -> stringResource(verb.numbered, entryNumberText(number))
        verb.reads && volume != null -> stringResource(Res.string.feed_inbox_read_volume, volume)
        else -> stringResource(if (newest) verb.newest else verb.alone)
    }
    // why: the button has room for the number alone, so a screen reader gets the title it opens too
    val spoken = if (blurred) label else stringResource(Res.string.feed_highlight_counts, label, event.title)
    FilledTonalButton(onClick, modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT).semantics { contentDescription = spoken }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(verb.icon, null, Modifier.size(20.dp))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        // why: two lines hold the number at the largest text sizes, where one would cut it off
        Text(label, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
@ReadOnlyComposable
private fun isBlurred(event: InboxEvent): Boolean = LocalContentGate.current.visibility(event) != ContentVisibility.SHOW

/** Whether what is about to leave (a row, a card or a button) has the keyboard focus; a tap leaves the focus alone. */
private class HeldFocus {
    var held = false
}

/** Moves focus to the next stop down, or the other way where there is none: a row that left with it would send it back to the start of the window. */
private fun FocusManager.leaveRow(up: Boolean) {
    val first = if (up) FocusDirection.Up else FocusDirection.Down
    val second = if (up) FocusDirection.Down else FocusDirection.Up
    if (!moveFocus(first)) moveFocus(second)
}

/** One entry of a card: its name, its day and a check that marks it seen; [onCardLeave] moves the focus on when the card goes with it, and is null while others stay. */
@Composable
private fun EntryRow(event: InboxEvent, sections: Boolean, today: LocalDate, zone: TimeZone, events: InboxEvents, last: Boolean, onCardLeave: (() -> Unit)?) {
    val manager = LocalFocusManager.current
    val held = remember { HeldFocus() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT).clickable(role = Role.Button) { events.onOpen(event) }.padding(start = Spacing.lg, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val name = rememberCardText(remember(event) { event.toPlayItem() }, event.title)
        if (name.translated) AiMark(Modifier.padding(end = Spacing.xs), spoken = true)
        GatedTitle(entryName(event, name.title, sections), isBlurred(event), MaterialTheme.typography.titleSmall, Modifier.weight(1f))
        Text(
            rememberDateLabel(event.eventAtMillis, today, zone),
            Modifier.padding(start = Spacing.md, end = Spacing.xs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        IconAction(
            Icons.Default.Done,
            stringResource(Res.string.feed_inbox_mark_entry),
            {
                if (held.held) onCardLeave?.invoke() ?: manager.leaveRow(up = last)
                events.onSeen(event)
            },
            Modifier.testTag("feed-inbox-seen-${event.source}/${event.itemId}").onFocusChanged { held.held = it.hasFocus },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** An entry's [title], after its place in the work where the title leaves the number out or the card lists several [sections]. */
@Composable
private fun entryName(event: InboxEvent, title: String, sections: Boolean): String {
    val number = event.entry?.number
    if (number == null || (!sections && namesNumber(event.title, entryNumberText(number)))) return title
    val place = entryLabel(Terms.of(event.type), event.entry?.section?.takeIf { sections }, number)
    return listOfNotNull(place, title.ifBlank { null }).joinToString(" · ")
}

/** Whether [title] holds [number] as a number of its own: "Episode 1" names 1, "Episode 12" and "Part 1.5" do not. */
internal fun namesNumber(title: String, number: String): Boolean = Regex("(?<![\\d.])${Regex.escape(number)}(?!\\d|\\.\\d)").containsMatchIn(title)

/** The way to the entries a card leaves out and back; closed, it also says how old they get. */
@Composable
private fun CardFoot(group: InboxGroup, count: Int, rows: List<InboxEvent>?, shown: Int?, today: LocalDate, zone: TimeZone, onShow: (Int?) -> Unit) {
    val hidden = (count - (shown ?: FIRST_ENTRIES)).coerceAtLeast(0)
    val first = remember { FocusRequester() }
    val held = remember { HeldFocus() }
    val state = stringResource(if (shown == null) CoreRes.string.common_collapsed else CoreRes.string.common_expanded)
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        // why: one button that changes its words, so the keyboard focus stays on it
        TextButton(
            { onShow(if (hidden > 0) (shown ?: 0) + ENTRY_STEP else null) },
            Modifier.focusRequester(first).semantics { stateDescription = state }.testTag("feed-inbox-more-${group.key.id}"),
        ) { FootLabel(if (hidden > 0) stringResource(Res.string.feed_inbox_more, hidden) else stringResource(Res.string.feed_inbox_less)) }
        if (shown != null) {
            if (hidden > 0) {
                TextButton(
                    {
                        // why: this button goes when the card closes, and keyboard focus would go with it
                        if (held.held) first.requestFocus()
                        onShow(null)
                    },
                    Modifier.onFocusChanged { held.held = it.hasFocus }.testTag("feed-inbox-less-${group.key.id}"),
                ) { FootLabel(stringResource(Res.string.feed_inbox_less)) }
            }
        } else {
            val oldest = rememberDateLabel(group.oldestPendingAtMillis, today, zone)
            val listed = rows.orEmpty().map { rememberDateLabel(it.eventAtMillis, today, zone) }
            if (rows != null && oldest !in listed) {
                Text(
                    stringResource(Res.string.feed_inbox_oldest, oldest),
                    // why: it ends under the days of the rows, clear of their check buttons
                    Modifier.weight(1f, fill = false).padding(end = ROW_HEIGHT + Spacing.xs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FootLabel(text: String) = Text(text, style = MaterialTheme.typography.labelMedium)

/** A title of at most two lines, masked and blurred like a media card's while the content gate blurs what it names. */
@Composable
private fun GatedTitle(title: String, blurred: Boolean, style: TextStyle, modifier: Modifier = Modifier) {
    if (!blurred) {
        Text(title, modifier, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
        return
    }
    val label = stringResource(CoreRes.string.sfw_blurred)
    Text(title.masked(), modifier.clearAndSetSemantics { contentDescription = label }.sfwBlur(true), style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun rememberDateLabel(millis: Long, today: LocalDate, zone: TimeZone): String = dayLabel(remember(millis, today, zone) { groupByDay(listOf(millis), today, zone) { it }.first().first })

/** The follow a group came from. */
internal fun List<Subscription>.followOf(group: InboxGroup): Subscription? = firstOrNull { SubKey(it.source, it.creatorId) in group.follows }

@Composable
private fun EntrySkeleton(shown: Boolean) = Row(Modifier.fillMaxWidth().height(ROW_HEIGHT).padding(horizontal = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
    if (shown) SkeletonLines(MaterialTheme.typography.titleSmall, Modifier.weight(1f), 0.5f)
}

/** Measures like an [InboxCard] of a series with more entries than it lists. */
@Composable
internal fun InboxCardSkeleton(modifier: Modifier = Modifier) {
    val type = MaterialTheme.typography
    val shape = MaterialTheme.shapes.large
    Card(
        modifier.fillMaxWidth().contrastOutline(shape).testTag("feed-inbox-skeleton").clearAndSetSemantics {},
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg, bottom = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            ThumbnailSkeleton(MaterialTheme.shapes.medium, Modifier.width(PORTRAIT_WIDTH), CardShape.PORTRAIT.aspect)
            Column(Modifier.weight(1f).heightIn(min = PORTRAIT_HEIGHT), verticalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.padding(end = Spacing.xxl)) {
                    SkeletonLines(type.titleMedium, Modifier, 0.8f)
                    SkeletonLines(type.bodyMedium, Modifier.padding(top = 2.dp), 0.5f)
                }
                SkeletonBlock(Modifier.fillMaxWidth().height(ROW_HEIGHT), CircleShape)
            }
        }
        repeat(FIRST_ENTRIES) { EntrySkeleton(shown = true) }
        Spacer(Modifier.height(ROW_HEIGHT))
    }
}
