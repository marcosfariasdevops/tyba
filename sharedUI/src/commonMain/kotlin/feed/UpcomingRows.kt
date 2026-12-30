package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.FiberNew
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isSeriesMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.portraitArt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.squareArt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Confidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.ReleaseState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Released
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GatedTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MaskedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.cadenceText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberWorkText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.whenText
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_daily
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_daily_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_daily_show
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_listened
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_notify
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_notify_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_opened
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_collapsed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_expanded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the rows of Upcoming do with a release and with the follow it is of. */
@Immutable
internal class UpcomingEvents(
    val onOpen: (Expected) -> Unit,
    val onPlay: (FeedItem) -> Unit,
    val onWork: (Subscription) -> Unit,
    val onNotify: (Subscription, Boolean) -> Unit,
    val onNotifySettings: () -> Unit,
    val onHide: (Subscription) -> Unit,
)

/** What the rows of Upcoming read beside the calendar: the [installed] sources' names, the works' artwork and whether new uploads notify at all. */
@Immutable
internal class UpcomingLook(val installed: List<InstalledExtension>, val art: WorkArt, val newUploads: Boolean)

/** Where a row's text starts, whatever the shape of its cover: the width of a landscape one. */
internal val COVER_SLOT = 84.dp
internal val RELEASE_COVER = 56.dp
private val PILL_HEIGHT = 24.dp

/** The narrowest list whose rows have their date beside the name, at the normal font size. */
private val BESIDE_WIDTH = 560.dp

/** A row's artwork: the picture of its follow or item, null while the content gate masks it, in the [shape] of its media; a [round] one is a channel's own picture. */
@Immutable
internal data class ReleaseCover(val name: String, val urls: List<String>, val pinned: KeptImage?, val source: String, val type: ContentType, val shape: CardShape, val round: Boolean, val blurred: Boolean)

/** The cover of the release expected: of the item its source announced, else of the work or the channel. */
internal fun Expected.cover(art: WorkArt): ReleaseCover {
    val kind = type ?: ContentType.VIDEO
    val announced = item?.thumbnail?.takeIf { follow.kind != SubscriptionKind.SERIES }
    return ReleaseCover(
        follow.name,
        listOfNotNull(announced ?: follow.avatar),
        art.cover(follow.source, follow.creatorId).takeIf { announced == null },
        follow.source,
        kind,
        cardShape(kind, if (follow.kind == SubscriptionKind.SERIES) ItemKind.SERIES else ItemKind.MEDIA),
        round = announced == null && follow.kind != SubscriptionKind.SERIES && !kind.squareArt && !kind.portraitArt,
        blurred = visibility != ContentVisibility.SHOW,
    )
}

/** The cover of what came out: the work's for an entry of a series, else its own. */
internal fun Released.cover(art: WorkArt): ReleaseCover {
    val series = item.isSeriesMedia(follow.kind)
    return ReleaseCover(
        item.title,
        listOfNotNull(if (series) follow.avatar else null, item.thumbnail, follow.avatar).distinct(),
        art.cover(follow.source, follow.creatorId).takeIf { series },
        item.source,
        item.type,
        cardShape(item.type, if (series) ItemKind.SERIES else item.itemKind),
        round = false,
        blurred = visibility != ContentVisibility.SHOW,
    )
}

@Composable
internal fun CoverImage(cover: ReleaseCover, height: Dp, modifier: Modifier = Modifier) {
    val size = modifier.height(height).width(if (cover.round) height else height * cover.shape.aspect)
    when {
        // why: a masked follow keeps the place of its cover, and nothing in it tells which one it is
        cover.blurred -> Box(size.clip(if (cover.round) CircleShape else MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest))

        cover.round -> Avatar(cover.name, cover.urls.firstOrNull(), size = height, source = cover.source)

        else -> Thumbnail(
            cover.urls,
            // why: a live to come is not live, and its badge would say so
            if (cover.type == ContentType.LIVE) ContentType.VIDEO else cover.type,
            size,
            aspect = cover.shape.aspect,
            shape = MaterialTheme.shapes.small,
            itemSource = cover.source,
            decorative = true,
            pinned = cover.pinned,
            typeBadge = false,
            height = height,
        )
    }
}

/** The label with the date of a release and how sure it is, which its icon and its colours repeat. */
@Composable
private fun Pill(text: String, icon: ImageVector, container: Color, content: Color, border: Color? = null) = Surface(
    Modifier.heightIn(min = PILL_HEIGHT),
    shape = CircleShape,
    color = container,
    contentColor = content,
    border = border?.let { BorderStroke(1.dp, it) },
) {
    Row(Modifier.padding(start = Spacing.sm, top = 2.dp, end = Spacing.md, bottom = 2.dp), Arrangement.spacedBy(Spacing.xs), Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

/** When [release] is expected, [dated] where nothing above it says the day. */
@Composable
internal fun WhenPill(release: Expected, dated: Boolean) {
    val colors = MaterialTheme.colorScheme
    val text = release.occurrence.whenText(dated)
    when {
        release.occurrence.late -> Pill(text, Icons.Outlined.Schedule, colors.errorContainer, colors.onErrorContainer)
        release.occurrence.confidence == Confidence.SCHEDULED -> Pill(text, Icons.Default.Check, colors.primary, colors.onPrimary)
        release.occurrence.confidence == Confidence.USUAL_DAY -> Pill(text, Icons.Default.Refresh, colors.secondaryContainer, colors.onSecondaryContainer)
        else -> Pill(text, Icons.Outlined.Schedule, Color.Transparent, colors.onSurfaceVariant, colors.outline)
    }
}

/** What the user did with [release]. */
@Composable
private fun StatePill(release: Released) {
    val colors = MaterialTheme.colorScheme
    when (release.state) {
        ReleaseState.FINISHED -> Pill(stringResource(release.item.type.finished), Icons.Default.Check, colors.surfaceContainerHighest, colors.onSurfaceVariant)
        ReleaseState.STARTED -> Pill(stringResource(Res.string.feed_upcoming_opened), Icons.Outlined.PlayArrow, colors.surfaceContainerHighest, colors.onSurfaceVariant)
        ReleaseState.NEW -> Pill(stringResource(Res.string.feed_upcoming_new), Icons.Outlined.FiberNew, colors.surfaceContainerHighest, colors.onSurface)
    }
}

private val ContentType.finished: StringResource
    get() = when (this) {
        ContentType.VIDEO, ContentType.LIVE -> Res.string.feed_upcoming_watched
        ContentType.COMIC, ContentType.BOOK -> Res.string.feed_upcoming_read
        ContentType.MUSIC, ContentType.PODCAST, ContentType.AUDIOBOOK -> Res.string.feed_upcoming_listened
    }

/** The name of [follow] as its cards write it, a series in the language of its translation. */
@Composable
internal fun rememberFollowName(follow: Subscription, type: ContentType?, blurred: Boolean): String = if (follow.kind != SubscriptionKind.SERIES) {
    follow.name
} else {
    rememberWorkText(follow.source, follow.creatorId, follow.name, remember(type, follow.avatar) { WorkInfo(type, follow.avatar) }, visible = !blurred).title
}

/** The corners of row [index] of [count] in one group: large at its ends, small between two rows. */
@Composable
@ReadOnlyComposable
internal fun groupedShape(index: Int, count: Int): Shape {
    val large = MaterialTheme.shapes.large
    val small = MaterialTheme.shapes.extraSmall
    val top = if (index == 0) large else small
    val bottom = if (index == count - 1) large else small
    return RoundedCornerShape(top.topStart, top.topEnd, bottom.bottomEnd, bottom.bottomStart)
}

/** Whether rows in a list [width] wide have room for the date beside the name; larger text asks for a wider one. */
@Composable
@ReadOnlyComposable
internal fun datesBeside(width: Dp): Boolean = width >= BESIDE_WIDTH * LocalDensity.current.fontScale

/** What the label of a row tells: when a release is expected, or what became of one that came out. */
private sealed interface RowLabel {
    data class When(val release: Expected, val dated: Boolean) : RowLabel

    data class State(val release: Released) : RowLabel
}

@Composable
private fun RowPill(label: RowLabel) = when (label) {
    is RowLabel.When -> WhenPill(label.release, label.dated)
    is RowLabel.State -> StatePill(label.release)
}

@Composable
private fun ReleaseRow(
    title: String,
    line: String,
    blurred: Boolean,
    cover: ReleaseCover,
    shape: Shape,
    beside: Boolean,
    label: RowLabel,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    slot: Boolean = true,
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
) {
    val row: @Composable (Modifier) -> Unit = { context ->
        Surface(
            onClick,
            context.fillMaxWidth().contrastOutline(shape).testTag(tag).semantics { this.selected = selected },
            shape = shape,
            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        ) {
            Row(Modifier.padding(start = Spacing.md, top = Spacing.sm, end = if (menu != null && beside) Spacing.xs else Spacing.md, bottom = Spacing.sm), Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
                Box(if (slot) Modifier.width(COVER_SLOT) else Modifier) { CoverImage(cover, RELEASE_COVER) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    GatedTitle(title, blurred, MaterialTheme.typography.titleMedium)
                    MaskedText(line, blurred = false, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    if (!beside) Box(Modifier.padding(top = Spacing.xs)) { RowPill(label) }
                }
                if (beside) RowPill(label)
                if (beside && menu != null) OverflowAction(items = menu)
            }
        }
    }
    if (menu == null) Box(modifier) { row(Modifier) } else ContextMenuBox(menu, modifier) { row(it) }
}

/** One release expected. [source] says where from in its line; [dated] puts the day in its label. */
@Composable
internal fun ExpectedRow(release: Expected, look: UpcomingLook, events: UpcomingEvents, shape: Shape, beside: Boolean, dated: Boolean, selected: Boolean, modifier: Modifier = Modifier, slot: Boolean = true) {
    val follow = release.follow
    val blurred = release.visibility != ContentVisibility.SHOW
    val family = release.families.minByOrNull { it.ordinal }?.let { stringResource(it.itemLabel) }
    val announced = release.item?.takeIf { follow.kind != SubscriptionKind.SERIES }
    // why: an announced item has a name of its own, and its channel goes in the line
    val title = announced?.title ?: rememberFollowName(follow, release.type, blurred)
    val channel = announced?.let { if (blurred) null else follow.name }
    val source = if (beside) sourceLabel(follow.source, look.installed) else null
    ReleaseRow(
        title,
        listOfNotNull(family, channel, source, release.cadenceText()).joinToString(" · "),
        blurred,
        remember(release, look.art) { release.cover(look.art) },
        shape,
        beside,
        RowLabel.When(release, dated),
        { events.onOpen(release) },
        "upcoming-expected-${follow.source}/${follow.creatorId}/${release.occurrence.date}",
        modifier,
        selected,
        slot,
        menu = { close -> ReleaseMenu(release, look, events, close) },
    )
}

@Composable
private fun ReleaseMenu(release: Expected, look: UpcomingLook, events: UpcomingEvents, close: () -> Unit) {
    val follow = release.follow
    OverflowItem(stringResource(follow.pageLabel), Icons.AutoMirrored.Filled.ArrowForward) {
        close()
        events.onWork(follow)
    }
    if (look.newUploads) {
        OverflowToggle(stringResource(Res.string.feed_upcoming_notify), Icons.Outlined.Notifications, follow.notify == NotifyMode.ALWAYS) { on ->
            close()
            events.onNotify(follow, on)
        }
    } else {
        OverflowItem(stringResource(Res.string.feed_upcoming_notify_settings), Icons.Outlined.Settings) {
            close()
            events.onNotifySettings()
        }
    }
    OverflowItem(stringResource(Res.string.feed_upcoming_hide), Icons.Outlined.VisibilityOff) {
        close()
        events.onHide(follow)
    }
}

internal val Subscription.pageLabel: StringResource get() = if (kind == SubscriptionKind.SERIES) CoreRes.string.series_open else CoreRes.string.channel_open

/** One release that came out; a tap opens it. */
@Composable
internal fun ReleasedRow(release: Released, look: UpcomingLook, events: UpcomingEvents, shape: Shape, beside: Boolean, modifier: Modifier = Modifier, slot: Boolean = true) {
    val blurred = release.visibility != ContentVisibility.SHOW
    val item = release.item
    val name = rememberFollowName(release.follow, item.type, blurred)
    val entry = item.entry?.number?.let { entryText(item.type, it) }
    // why: an entry often has its number for a title, which would then be said twice
    val own = item.title.takeIf { it.isNotBlank() && !blurred && entry?.equals(it, ignoreCase = true) != true && it != name }
    ReleaseRow(
        name,
        listOfNotNull(entry, own).joinToString(" · ").ifEmpty { stringResource(release.family.itemLabel) },
        blurred,
        remember(release, look.art) { release.cover(look.art) },
        shape,
        beside,
        RowLabel.State(release),
        { events.onPlay(item) },
        "upcoming-released-${item.source}/${item.itemId}",
        modifier,
        slot = slot,
    )
}

/** The one row of the [count] follows that post about every day, which lists them while [open]. */
@Composable
internal fun DailyRow(count: Int, open: Boolean, shape: Shape, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val state = stringResource(if (open) CoreRes.string.common_expanded else CoreRes.string.common_collapsed)
    Surface(
        onToggle,
        modifier.fillMaxWidth().contrastOutline(shape).testTag("upcoming-daily").semantics { stateDescription = state },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.heightIn(min = 48.dp).padding(start = Spacing.lg, top = Spacing.xs, end = Spacing.md, bottom = Spacing.xs), Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
            Text(pluralStringResource(Res.plurals.feed_upcoming_daily, count, count), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(if (open) Res.string.feed_upcoming_daily_hide else Res.string.feed_upcoming_daily_show), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** The heading over a group of releases. */
@Composable
internal fun ReleaseHeading(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(top = Spacing.lg, bottom = Spacing.sm).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

/** Measures like an [ExpectedRow]. */
@Composable
internal fun ReleaseRowSkeleton(shape: Shape, beside: Boolean) = Surface(Modifier.fillMaxWidth().testTag("upcoming-skeleton").clearAndSetSemantics {}, shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
    Row(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm), Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
        Box(Modifier.width(COVER_SLOT)) { SkeletonBlock(Modifier.size(RELEASE_COVER), MaterialTheme.shapes.small) }
        Column(Modifier.weight(1f)) {
            SkeletonLines(MaterialTheme.typography.titleMedium, Modifier, 0.5f)
            SkeletonLines(MaterialTheme.typography.bodySmall, Modifier.padding(top = 2.dp), 0.4f)
            if (!beside) SkeletonBlock(Modifier.padding(top = Spacing.xs).size(width = 112.dp, height = PILL_HEIGHT), CircleShape)
        }
        if (beside) SkeletonBlock(Modifier.size(width = 112.dp, height = PILL_HEIGHT), CircleShape)
    }
}

/** One row of a group of releases. [key] tells it from the others of its list. */
@Immutable
internal sealed interface GroupRow {
    val key: String

    data class Next(val release: Expected) : GroupRow {
        override val key: String get() = "next/${release.follow.source}/${release.follow.creatorId}/${release.occurrence.date}/${release.occurrence.itemId}"
    }

    data class Out(val release: Released) : GroupRow {
        override val key: String get() = "out/${release.item.source}/${release.item.itemId}"
    }

    data class Daily(val count: Int, val open: Boolean) : GroupRow {
        override val key: String get() = "daily"
    }
}

/** The rows of one group: what is [expected], what came out, and the [daily] follows as one row, with theirs under it while it is [open]. */
internal fun releaseRows(expected: List<Expected>, released: List<Released>, daily: List<Expected>, open: Boolean): List<GroupRow> = buildList {
    expected.mapTo(this) { GroupRow.Next(it) }
    released.mapTo(this) { GroupRow.Out(it) }
    if (daily.isNotEmpty()) add(GroupRow.Daily(daily.size, open))
    if (open) daily.mapTo(this) { GroupRow.Next(it) }
}

@Composable
internal fun ReleaseRowOf(row: GroupRow, look: UpcomingLook, events: UpcomingEvents, shape: Shape, beside: Boolean, dated: Boolean, picked: Expected?, onDaily: () -> Unit, modifier: Modifier = Modifier, slot: Boolean = true) = when (row) {
    is GroupRow.Next -> ExpectedRow(row.release, look, events, shape, beside, dated, selected = picked?.picked == row.release.picked, modifier, slot)
    is GroupRow.Out -> ReleasedRow(row.release, look, events, shape, beside, modifier, slot)
    is GroupRow.Daily -> DailyRow(row.count, row.open, shape, onDaily, modifier)
}
