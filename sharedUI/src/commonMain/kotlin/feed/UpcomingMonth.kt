package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.firstDayOfWeek
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedMonthYear
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.shortDayName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Confidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.ReleaseState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Released
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.UpcomingDay
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.keptImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.weekdayDate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_expected
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_go_today
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_grid
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_key_estimate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_key_late
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_key_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_key_sched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_key_seen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_key_usual
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_late_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_nothing_day
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_out
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_upcoming_previous
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val WEEK_DAYS = 7
private const val COVER_ASPECT = 2f / 3f
private const val ESTIMATE_ALPHA = 0.55f
private val MARK = 14.dp

/** The narrowest cell that is a box of its own with several covers; a narrower one is a place on a bare grid with one. */
private val ROOMY_CELL = 88.dp

/** How a release is marked on the grid. */
internal enum class CoverMark { SEEN, NEW, STARTED, SCHEDULED, USUAL, ESTIMATE, LATE }

private class DayCover(val cover: ReleaseCover, val mark: CoverMark)

private fun UpcomingDay.covers(art: WorkArt, oneByOne: Boolean): List<DayCover> = expected.filter { oneByOne || !it.daily }.map { DayCover(it.cover(art), it.mark) } + released.map { DayCover(it.cover(art), it.mark) }

private val Released.mark: CoverMark
    get() = when (state) {
        ReleaseState.FINISHED -> CoverMark.SEEN
        ReleaseState.STARTED -> CoverMark.STARTED
        ReleaseState.NEW -> CoverMark.NEW
    }

private val Expected.mark: CoverMark
    get() = when {
        occurrence.late -> CoverMark.LATE
        occurrence.confidence == Confidence.SCHEDULED -> CoverMark.SCHEDULED
        occurrence.confidence == Confidence.USUAL_DAY -> CoverMark.USUAL
        else -> CoverMark.ESTIMATE
    }

/** The bar over the grid: the month shown, the way to the ones beside it, and back to today. */
@Composable
internal fun MonthBar(state: UpcomingUiState, onTurn: (Int) -> Unit, onToday: () -> Unit, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.xs), Alignment.CenterVertically) {
    Text(
        localizedMonthYear(state.month).replaceFirstChar { it.uppercase() },
        Modifier.weight(1f, fill = false).padding(end = Spacing.sm).semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
        style = MaterialTheme.typography.titleLarge,
    )
    IconAction(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(Res.string.feed_upcoming_previous), { onTurn(-1) }, Modifier.testTag("upcoming-previous"), enabled = state.hasPrevious)
    IconAction(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(Res.string.feed_upcoming_next), { onTurn(1) }, Modifier.testTag("upcoming-next"), enabled = state.hasNext)
    TextButton(onToday, Modifier.testTag("upcoming-today")) { Text(stringResource(Res.string.feed_upcoming_go_today)) }
}

/** The month of [state] as a grid of whole weeks, [width] wide, each day with the covers of what came out and what is expected. A tap picks the day. */
@Composable
internal fun MonthGrid(state: UpcomingUiState, width: Dp, onPick: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val first = remember { firstDayOfWeek() }
    val days = remember(state.month, first) { monthDays(state.month, first) }
    val held = remember(state.calendar) { state.calendar?.days.orEmpty().associateBy { it.date } }
    val roomy = width / WEEK_DAYS >= ROOMY_CELL
    val gap = if (roomy) 2.dp else 0.dp
    Column(modifier.fillMaxWidth().testTag("upcoming-month"), Arrangement.spacedBy(gap)) {
        Row(Modifier.fillMaxWidth().padding(bottom = Spacing.xs).clearAndSetSemantics {}) {
            days.take(WEEK_DAYS).forEach { Text(shortDayName(it.dayOfWeek), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, softWrap = false) }
        }
        days.chunked(WEEK_DAYS).forEach { week ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(gap)) {
                week.forEach { date -> DayCell(date, held[date], state, (width - gap * (WEEK_DAYS - 1)) / WEEK_DAYS, roomy, onPick, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, day: UpcomingDay?, state: UpcomingUiState, width: Dp, roomy: Boolean, onPick: (LocalDate) -> Unit, modifier: Modifier) {
    val covers = remember(day, state.art, state.oneByOne) { day?.covers(state.art, state.oneByOne).orEmpty() }
    val selected = date == state.day
    val spoken = daySpoken(date, day)
    val shape = MaterialTheme.shapes.small
    val colors = MaterialTheme.colorScheme
    val container = when {
        selected -> colors.surfaceContainerHighest
        roomy -> colors.surfaceContainer
        else -> Color.Transparent
    }
    val inset = if (roomy) Spacing.sm else 2.dp
    val coverHeight = if (roomy) 48.dp else 38.dp
    val coverWidth = coverHeight * COVER_ASPECT
    Column(
        modifier.clip(shape).background(container).then(if (selected) Modifier.contrastOutline(shape) else Modifier)
            .selectable(selected, role = Role.Button) { onPick(date) }
            .testTag("upcoming-day-$date")
            .semantics { contentDescription = spoken }
            .padding(horizontal = inset, vertical = Spacing.xs),
        horizontalAlignment = if (roomy) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        DayNumber(date, state)
        val fit = if (roomy) ((width - inset * 2 + Spacing.xs) / (coverWidth + Spacing.xs)).toInt().coerceAtLeast(1) else 1
        Box(Modifier.padding(top = Spacing.xs).heightIn(min = coverHeight + if (roomy) Spacing.xl else 6.dp)) {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) { covers.take(fit).forEach { MarkedCover(it.cover, it.mark, coverHeight) } }
                if (roomy) {
                    val left = covers.size - fit
                    val late = covers.any { it.mark == CoverMark.LATE }
                    Row(Modifier.padding(top = Spacing.xs), Arrangement.spacedBy(Spacing.sm)) {
                        if (late) Text(stringResource(Res.string.feed_upcoming_late_short), style = MaterialTheme.typography.labelSmall, color = colors.error, maxLines = 1)
                        if (left > 0) Text("+$left", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
            if (!roomy && covers.size > 1) {
                // why: a wide count hangs over the cover's corner and does not push it off the day's centre
                val hanging = Modifier.align(Alignment.BottomEnd).layout { measurable, constraints ->
                    val badge = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
                    layout(0, badge.height) { badge.placeRelative(10.dp.roundToPx() - badge.width, 0) }
                }
                Badge(hanging, containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer) { Text("+${covers.size - 1}") }
            }
        }
    }
}

@Composable
private fun DayNumber(date: LocalDate, state: UpcomingUiState) {
    val colors = MaterialTheme.colorScheme
    val today = date == state.today
    val outside = date.month != state.month.month
    val size = with(LocalDensity.current) { 24.sp.toDp() }
    Box(Modifier.size(size).clip(CircleShape).background(if (today) colors.primary else Color.Transparent), Alignment.Center) {
        val color = when {
            today -> colors.onPrimary
            outside -> colors.outline
            else -> colors.onSurface
        }
        Text(date.day.toString(), style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, softWrap = false)
    }
}

/** What a screen reader hears of a day: its date and how much came out and is expected. */
@Composable
private fun daySpoken(date: LocalDate, day: UpcomingDay?): String = listOfNotNull(weekdayDate(date), day?.let { countLine(it) }).joinToString(", ")

/** "3 expected · 2 came out"; null for a day with neither. */
@Composable
internal fun countLine(day: UpcomingDay): String? {
    val expected = day.expected.size.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.feed_upcoming_expected, it, it) }
    val out = day.released.size.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.feed_upcoming_out, it, it) }
    return listOfNotNull(expected, out).joinToString(" · ").ifEmpty { null }
}

/** A cover on the grid with its [mark]: known ones are solid, an estimate faded and outlined, one its source dated outlined in the primary colour. */
@Composable
private fun MarkedCover(cover: ReleaseCover?, mark: CoverMark, height: Dp) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraSmall
    val outline = when (mark) {
        CoverMark.SCHEDULED -> colors.primary
        CoverMark.ESTIMATE -> colors.outline
        CoverMark.LATE -> colors.error
        else -> null
    }
    Box(Modifier.size(height * COVER_ASPECT, height)) {
        Box(Modifier.fillMaxSize().then(if (outline == null) Modifier else Modifier.border(if (mark == CoverMark.SCHEDULED) 2.dp else 1.dp, outline, shape).padding(if (mark == CoverMark.SCHEDULED) 3.dp else 0.dp))) {
            SmallCover(cover, Modifier.fillMaxSize().alpha(if (mark == CoverMark.SEEN || mark == CoverMark.ESTIMATE) ESTIMATE_ALPHA else 1f).clip(shape))
        }
        when (mark) {
            CoverMark.SEEN -> Box(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(MARK).clip(CircleShape).background(colors.primary), Alignment.Center) { Icon(Icons.Default.Check, null, Modifier.size(10.dp), tint = colors.onPrimary) }
            CoverMark.NEW -> Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(MARK).clip(CircleShape).background(colors.surface).padding(2.dp).clip(CircleShape).background(colors.error))
            else -> Unit
        }
    }
}

// why: a picture this small has no room for the button that loads a failed one again, so it only falls back to the type's icon
@Composable
private fun SmallCover(cover: ReleaseCover?, modifier: Modifier) = Box(modifier.background(if (cover == null) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
    if (cover == null || cover.blurred) return@Box
    val context = LocalPlatformContext.current
    val url = cover.urls.firstOrNull()
    val model = cover.pinned?.let { keptImageModel(context, it) } ?: url?.let { sourceImageModel(context, it, cover.source) }
    Icon(cover.type.feedKind(false).itemIcon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
    if (model != null) AsyncImage(model, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop)
}

/** What the marks of the days in [state] mean. */
@Composable
internal fun MonthLegend(state: UpcomingUiState, modifier: Modifier = Modifier) {
    val marks = remember(state.calendar, state.oneByOne) { state.calendar?.days.orEmpty().flatMap { day -> day.covers(WorkArt.EMPTY, state.oneByOne).map { it.mark } }.toSet() }
    val named = CoverMark.entries.mapNotNull { mark -> mark.meaning?.takeIf { mark in marks }?.let { mark to it } }
    if (named.isEmpty()) return
    Column(modifier.fillMaxWidth().testTag("upcoming-legend"), Arrangement.spacedBy(Spacing.md)) {
        Text(stringResource(Res.string.feed_upcoming_grid), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        named.forEach { (mark, meaning) ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                MarkedCover(null, mark, 38.dp)
                Text(stringResource(meaning), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val CoverMark.meaning: StringResource?
    get() = when (this) {
        CoverMark.SEEN -> Res.string.feed_upcoming_key_seen
        CoverMark.NEW -> Res.string.feed_upcoming_key_new
        CoverMark.STARTED -> null
        CoverMark.SCHEDULED -> Res.string.feed_upcoming_key_sched
        CoverMark.USUAL -> Res.string.feed_upcoming_key_usual
        CoverMark.ESTIMATE -> Res.string.feed_upcoming_key_estimate
        CoverMark.LATE -> Res.string.feed_upcoming_key_late
    }

/** The releases of the day picked in [state], what is expected first, with the daily follows in one row unless [oneByOne][UpcomingUiState.oneByOne]. */
@Composable
internal fun DayReleases(state: UpcomingUiState, look: UpcomingLook, events: UpcomingEvents, beside: Boolean, slot: Boolean, modifier: Modifier = Modifier) {
    val day = state.calendar?.days?.firstOrNull { it.date == state.day }
    if (day == null) {
        if (state.calendar != null) Text(stringResource(Res.string.feed_upcoming_nothing_day), modifier.testTag("upcoming-day-empty"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    var open by rememberSaveable(state.day.toString()) { mutableStateOf(false) }
    val rows = remember(day, state.oneByOne, open) {
        val (daily, own) = day.expected.partition { it.daily && !state.oneByOne }
        releaseRows(own, day.released, daily, open)
    }
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
        rows.forEachIndexed { i, row ->
            key(row.key) { ReleaseRowOf(row, look, events, groupedShape(i, rows.size), beside, dated = false, picked = state.details, onDaily = { open = !open }, slot = slot) }
        }
    }
}
