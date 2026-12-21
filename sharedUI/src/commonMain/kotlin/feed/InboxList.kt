package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dayLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSkeletonDelay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_collapsed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_expanded
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_inbox_show
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The id one Inbox group goes by in the list's keys and in the saved set of open groups. */
internal val InboxGroupKey.id: String
    get() = when (this) {
        is InboxGroupKey.Series -> "series/${work.source}/${work.seriesId}"
        is InboxGroupKey.Publisher -> "publisher/$subSource/$subCreatorId"
    }

/** The rows the Inbox list draws: a group, then, while it is open, its entries. */
private sealed interface InboxRow {
    val key: String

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
 * skeletons; an empty list draws [empty]. [entries] is read only for the groups in [expanded].
 */
@Composable
internal fun InboxList(
    groups: List<InboxGroup>?,
    state: LazyListState,
    expanded: List<String>,
    onToggle: (String) -> Unit,
    entries: (InboxGroupKey) -> Flow<List<InboxEvent>>,
    subscriptions: List<Subscription>,
    art: WorkArt,
    today: LocalDate,
    zone: TimeZone,
    onPlay: (PlayItem) -> Unit,
    empty: @Composable () -> Unit,
) {
    if (groups == null) {
        val shown = rememberSkeletonDelay()
        Column(Modifier.fillMaxSize()) {
            if (shown.value) repeat(SKELETON_ROWS) { SkeletonRow(shape = CardShape.SQUARE) }
        }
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
            val events by flow.collectAsStateWithLifecycle(emptyList())
            events
        }
    }
    val rows = buildList {
        groups.forEach { group ->
            val events = loaded[group.key.id]
            add(InboxRow.Head(group, events != null))
            events?.forEach { add(InboxRow.Entry(group, it)) }
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = Sizes.formMax).fillMaxSize().testTag("feed-inbox-list"), state) {
            items(rows, key = { it.key }, contentType = { it::class }) { row ->
                when (row) {
                    is InboxRow.Head -> GroupRow(row, subscriptions, art, today, zone, onToggle)
                    is InboxRow.Entry -> EntryRow(row.event, today, zone, onPlay)
                }
            }
        }
    }
}

@Composable
private fun GroupRow(row: InboxRow.Head, subscriptions: List<Subscription>, art: WorkArt, today: LocalDate, zone: TimeZone, onToggle: (String) -> Unit) {
    val group = row.group
    val (source, creatorId) = when (val k = group.key) {
        is InboxGroupKey.Publisher -> k.subSource to k.subCreatorId
        is InboxGroupKey.Series -> k.work.source to k.work.seriesId
    }
    val cover = if (group.key is InboxGroupKey.Series) art.poster(source, creatorId) else null
    val blurred = group.visibility != ContentVisibility.SHOW
    val expansion = stringResource(if (row.open) Res.string.common_expanded else Res.string.common_collapsed)
    val action = stringResource(if (row.open) Res.string.feed_inbox_hide else Res.string.feed_inbox_show)
    ListItem(
        headlineContent = { GatedTitle(group.title, blurred) },
        supportingContent = { Text(dateLabel(group.newestAtMillis, today, zone)) },
        leadingContent = {
            when {
                cover != null -> Thumbnail(
                    listOf(cover),
                    group.contentTypes.firstOrNull() ?: ContentType.COMIC,
                    Modifier.width(Sizes.avatar),
                    aspect = CardShape.PORTRAIT.aspect,
                    shape = MaterialTheme.shapes.small,
                    itemSource = source,
                    decorative = true,
                    blurred = blurred,
                )

                // why: an avatar or its initial would name the channel the title masks
                blurred -> Box(Modifier.size(Sizes.avatar).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))

                else -> Avatar(group.title, subscriptions.firstOrNull { SubKey(it.source, it.creatorId) in group.follows }?.avatar, Sizes.avatar, source = source)
            }
        },
        trailingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(pluralStringResource(Res.plurals.feed_highlight_new, group.pendingCount, group.pendingCount), style = MaterialTheme.typography.labelLarge)
                Icon(if (row.open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
        },
        // why: the arrow has no name, so the row itself says whether it is open and what a tap does
        modifier = Modifier.clickable(onClickLabel = action, role = Role.Button) { onToggle(group.key.id) }
            .semantics { stateDescription = expansion }.testTag("feed-inbox-group-${group.key.id}"),
    )
}

@Composable
private fun EntryRow(event: InboxEvent, today: LocalDate, zone: TimeZone, onPlay: (PlayItem) -> Unit) {
    val blurred = LocalContentGate.current.visibility(event) != ContentVisibility.SHOW
    val shape = cardShape(event.type, event.itemKind)
    ListItem(
        headlineContent = { GatedTitle(event.title, blurred) },
        supportingContent = { Text(dateLabel(event.publishedAtMillis ?: event.firstSeenAtMillis, today, zone)) },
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
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onPlay(event.toPlayItem()) }.padding(start = Spacing.xl),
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
private fun dateLabel(millis: Long, today: LocalDate, zone: TimeZone): String = dayLabel(remember(millis, today, zone) { groupByDay(listOf(millis), today, zone) { it }.first().first })
