package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedMonthDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.shortDayName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Confidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Expected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.ForecastReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming.Occurrence
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_about_time
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_around
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_date_about_time
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_date_time
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_entry_chapter
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_entry_episode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_entry_issue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_entry_track
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_every_day
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_every_days
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_every_months
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_every_weeks
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_expected
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_expected_around
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_expected_late
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_friday
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_late
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_monday
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_next_release
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_range
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_saturday
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_see
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_sunday
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_thursday
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_tuesday
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_wednesday
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_weekday_date
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_why_daily
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_why_gap
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_why_scheduled
import io.gitlab.marcosfariasdev.tyba.uicore.resources.upcoming_why_weekday
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Instant

private const val DAY_MILLIS = 24.0 * 3_600_000
private const val WEEK_DAYS = 7
private const val MONTH_DAYS = 30.44

/** From this gap on, months say it better than days, and the nearest whole month is right while it is at most [MONTH_SLACK] days off. */
private const val MONTHLY_DAYS = 25
private const val MONTH_SLACK = 6

/** What a [Cadence] counts. */
enum class CadenceUnit { DAY, WEEK, MONTH }

/** A usual gap as it is said: every [count] [unit]s. */
data class Cadence(val count: Int, val unit: CadenceUnit)

/** The [Cadence] of a usual gap of [gapMillis]: whole weeks and months where the gap is about that, else days. */
fun cadenceOf(gapMillis: Long): Cadence {
    val days = (gapMillis / DAY_MILLIS).roundToInt().coerceAtLeast(1)
    val weeks = (days / WEEK_DAYS.toDouble()).roundToInt()
    val months = (days / MONTH_DAYS).roundToInt()
    return when {
        days >= MONTHLY_DAYS && abs(days - months * MONTH_DAYS) <= MONTH_SLACK -> Cadence(months, CadenceUnit.MONTH)
        days >= MONTHLY_DAYS || (weeks > 0 && abs(days - weeks * WEEK_DAYS) <= 1) -> Cadence(weeks, CadenceUnit.WEEK)
        else -> Cadence(days, CadenceUnit.DAY)
    }
}

/** The weekday a follow comes out on every week; null when it has none, or skips weeks. */
private val ForecastReason.weekday: DayOfWeek? get() = slot?.day?.takeIf { gapMillis.let { it == null || cadenceOf(it) == Cadence(1, CadenceUnit.WEEK) } }

@Composable
private fun weekdayText(day: DayOfWeek): String = stringResource(
    when (day) {
        DayOfWeek.MONDAY -> CoreRes.string.upcoming_monday
        DayOfWeek.TUESDAY -> CoreRes.string.upcoming_tuesday
        DayOfWeek.WEDNESDAY -> CoreRes.string.upcoming_wednesday
        DayOfWeek.THURSDAY -> CoreRes.string.upcoming_thursday
        DayOfWeek.FRIDAY -> CoreRes.string.upcoming_friday
        DayOfWeek.SATURDAY -> CoreRes.string.upcoming_saturday
        DayOfWeek.SUNDAY -> CoreRes.string.upcoming_sunday
    },
)

@Composable
private fun gapText(gapMillis: Long): String {
    val every = cadenceOf(gapMillis)
    if (every == Cadence(1, CadenceUnit.DAY)) return stringResource(CoreRes.string.upcoming_every_day)
    val words = when (every.unit) {
        CadenceUnit.DAY -> CoreRes.plurals.upcoming_every_days
        CadenceUnit.WEEK -> CoreRes.plurals.upcoming_every_weeks
        CadenceUnit.MONTH -> CoreRes.plurals.upcoming_every_months
    }
    return pluralStringResource(words, every.count, every.count)
}

/** How often a follow releases, for a line of facts: "Tuesdays", "every 10 days"; null when its releases say nothing. */
@Composable
fun Expected.cadenceText(): String? {
    val day = reason.weekday
    val gap = reason.gapMillis
    return when {
        daily -> stringResource(CoreRes.string.upcoming_every_day)
        day != null -> weekdayText(day)
        gap != null && occurrence.confidence != Confidence.SCHEDULED -> gapText(gap)
        else -> null
    }
}

/** Why this date, as a sentence: the source gave it, or how often the follow releases. */
@Composable
fun Expected.whyText(): String? {
    val day = reason.weekday
    val gap = reason.gapMillis
    return when {
        occurrence.confidence == Confidence.SCHEDULED -> stringResource(CoreRes.string.upcoming_why_scheduled)
        daily -> stringResource(CoreRes.string.upcoming_why_daily)
        day != null -> stringResource(CoreRes.string.upcoming_why_weekday, weekdayText(day))
        gap != null -> stringResource(CoreRes.string.upcoming_why_gap, gapText(gap))
        else -> null
    }
}

/** [date] with its weekday and without its year: "Tue, Dec 29". */
@Composable
fun weekdayDate(date: LocalDate): String = stringResource(CoreRes.string.upcoming_weekday_date, shortDayName(date.dayOfWeek), localizedMonthDay(date))

/** The days from [from] to [to], the month once when both are in it: "Jan 11 – 17", "Jan 28 – Feb 3". */
@Composable
fun dateRange(from: LocalDate, to: LocalDate): String {
    val (first, last) = shortRange(localizedMonthDay(from), localizedMonthDay(to), sameMonth = from.month == to.month)
    return stringResource(CoreRes.string.upcoming_range, first, last)
}

/** [first] and [last], the texts of two days, without the words they share in the [sameMonth]: the month's stay where the locale puts them, before the first day or after the last. */
internal fun shortRange(first: String, last: String, sameMonth: Boolean): Pair<String, String> {
    // why: where the month is a number too, its characters do not tell it from the day, so both dates stay whole
    if (!sameMonth || listOf(first, last).any { NUMBER.findAll(it).count() != 1 }) return first to last
    val month = first.takeWhile { !it.isDigit() }
    val tail = first.takeLastWhile { !it.isDigit() }
    return if (month.isEmpty()) first.removeSuffix(tail) to last else first to last.removePrefix(month)
}

private val NUMBER = Regex("\\d+")

private fun timeText(atMillis: Long): String = localizedTime(Instant.fromEpochMilliseconds(atMillis).toLocalDateTime(systemTimeZone()).time, TextLength.SHORT)

/** When a release is expected, for its label: the time under a heading that has the day, with the date where the heading does not ([dated]); an estimate always has its days. */
@Composable
fun Occurrence.whenText(dated: Boolean): String {
    val late = due
    val at = atMillis?.let(::timeText)
    val day = localizedMonthDay(date)
    return when {
        late != null -> stringResource(CoreRes.string.upcoming_late, localizedMonthDay(late))
        confidence == Confidence.ESTIMATE && from != to -> dateRange(from, to)
        confidence == Confidence.ESTIMATE -> stringResource(CoreRes.string.upcoming_around, day)
        at == null -> day
        confidence == Confidence.SCHEDULED -> if (dated) stringResource(CoreRes.string.upcoming_date_time, day, at) else at
        else -> if (dated) stringResource(CoreRes.string.upcoming_date_about_time, day, at) else stringResource(CoreRes.string.upcoming_about_time, at)
    }
}

/** The entry [number] of a work of [type] in full: "Episode 9". */
@Composable
fun entryText(type: ContentType?, number: Double): String = stringResource(
    when (type?.let { Terms.of(it).entry }) {
        EntryTerm.CHAPTER -> CoreRes.string.upcoming_entry_chapter
        EntryTerm.ISSUE -> CoreRes.string.upcoming_entry_issue
        EntryTerm.TRACK -> CoreRes.string.upcoming_entry_track
        EntryTerm.EPISODE, null -> CoreRes.string.upcoming_entry_episode
    },
    entryNumberText(number),
)

/** What the release expected is called: its place in the work when the numbers so far tell, else only that it is the next. */
@Composable
fun Expected.releaseText(): String = occurrence.number?.let { entryText(type, it) } ?: stringResource(CoreRes.string.upcoming_next_release)

@Composable
private fun Expected.expectedText(): String {
    val name = releaseText()
    val due = occurrence.due
    return when {
        due != null -> stringResource(CoreRes.string.upcoming_expected_late, name, localizedMonthDay(due))
        occurrence.confidence == Confidence.ESTIMATE && occurrence.from == occurrence.to -> stringResource(CoreRes.string.upcoming_expected_around, name, localizedMonthDay(occurrence.date))
        else -> stringResource(CoreRes.string.upcoming_expected, name, occurrence.whenText(dated = true))
    }
}

/** The line of a followed work's or channel's page with its next release [expected] (docs/ui.md); its button shows it in Upcoming. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NextReleaseLine(expected: Expected, modifier: Modifier = Modifier) {
    val nav = LocalShell.current.nav
    OutlinedCard(modifier.fillMaxWidth().testTag("next-release"), shape = MaterialTheme.shapes.large) {
        // why: beside a long name or at a large font the button takes a line of its own, and nothing is cut
        FlowRow(
            Modifier.fillMaxWidth().padding(start = Spacing.lg, top = Spacing.sm, end = Spacing.sm, bottom = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.padding(vertical = Spacing.xs), Arrangement.spacedBy(Spacing.lg), Alignment.CenterVertically) {
                Icon(Icons.Outlined.CalendarMonth, null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(expected.expectedText(), style = MaterialTheme.typography.titleMedium)
                    expected.whyText()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            TextButton({ nav.openUpcoming(expected.follow.key) }, Modifier.testTag("next-release-open")) { Text(stringResource(CoreRes.string.upcoming_see)) }
        }
    }
}
