package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** How a [StatsBucket] is captioned under its bar. */
public enum class BucketLabel { NONE, WEEKDAY, DAY_OF_MONTH, MONTH, TODAY }

/** One bar: a day (daily series) or the month starting at [start]. */
public data class StatsBucket(val start: LocalDate, val watchedMillis: Long, val label: BucketLabel)

/** One donut slice; [channel] is null for the shared "Other" slice, and its [ChannelStats.creatorId] is null for items without a channel. */
public data class StatsSlice(val channel: ChannelStats?, val watchedMillis: Long, val percent: Int, val isOther: Boolean)

/** Everything the Stats tab draws for a period, decided away from the UI. */
public data class StatsReport(
    /** Bars are days when true, months otherwise. */
    val daily: Boolean,
    val buckets: List<StatsBucket>,
    /** Days the average is spread over. */
    val spanDays: Long,
    val averageMillis: Long,
    /** The top [NAMED_SLICES] channels, then one "Other" slice for the rest; percents sum to 100. */
    val slices: List<StatsSlice>,
    /** Whole-number share of every channel in [WatchStats.channels], parallel to it; sums to 100. */
    val channelPercents: List<Int>,
)

public const val NAMED_SLICES: Int = 5
public const val MAX_MONTH_BUCKETS: Int = 24
private const val MAX_DAILY_BUCKETS = 31
private const val WEEKDAY_LABEL_DAYS = 7
private const val DAY_LABEL_STEP = 5

/** Whole-number shares of [parts] in their sum that add up to exactly 100 (largest remainder), all zero when the sum is. */
public fun percentages(parts: List<Long>): List<Int> {
    val whole = parts.sum()
    if (whole <= 0) return parts.map { 0 }
    val floors = parts.map { (it * 100 / whole).toInt() }
    val spare = 100 - floors.sum()
    val bump = parts.indices.sortedWith(compareByDescending<Int> { parts[it] * 100 % whole }.thenBy { it }).take(spare).toSet()
    return floors.mapIndexed { i, p -> if (i in bump) p + 1 else p }
}

/** Turns [stats] of [period] into a [StatsReport]; [today] is the current day in the zone the days of [stats] were cut in. */
public fun statsReport(stats: WatchStats, period: StatsPeriod, today: LocalDate): StatsReport {
    // why: "All time" spans from the first watched day, so its average is not diluted by days before any history
    val spanDays = (period.days ?: stats.days.firstOrNull()?.first?.let { it.daysUntil(today) + 1L } ?: 1).coerceAtLeast(1)
    val channelPercents = percentages(stats.channels.map { it.watchedMillis })
    val named = stats.channels.take(NAMED_SLICES).mapIndexed { i, c -> StatsSlice(c, c.watchedMillis, channelPercents[i], false) }
    val rest = stats.channels.drop(NAMED_SLICES).sumOf { it.watchedMillis }
    val slices = if (rest > 0) named + StatsSlice(null, rest, channelPercents.drop(NAMED_SLICES).sum(), true) else named
    val count = period.days
    val daily = count != null && count <= MAX_DAILY_BUCKETS
    return StatsReport(daily, if (daily) dayBuckets(stats, count, today) else monthBuckets(stats, count, today), spanDays, stats.watchedMillis / spanDays, slices, channelPercents)
}

private fun dayBuckets(stats: WatchStats, count: Long, today: LocalDate): List<StatsBucket> {
    val byDay = stats.days.toMap()
    return (count - 1 downTo 0).map { today.minus(it, DateTimeUnit.DAY) }.mapIndexed { i, d ->
        val label = when {
            count <= WEEKDAY_LABEL_DAYS -> BucketLabel.WEEKDAY
            d == today -> BucketLabel.TODAY
            (count - 1 - i) % DAY_LABEL_STEP == 0L -> BucketLabel.DAY_OF_MONTH
            else -> BucketLabel.NONE
        }
        StatsBucket(d, byDay[d] ?: 0, label)
    }
}

private fun firstOfMonth(date: LocalDate): LocalDate = LocalDate(date.year, date.month, 1)

private fun monthBuckets(stats: WatchStats, count: Long?, today: LocalDate): List<StatsBucket> {
    val first = firstOfMonth(if (count != null) today.minus(count - 1, DateTimeUnit.DAY) else stats.days.firstOrNull()?.first ?: today)
    val byMonth = stats.days.groupBy { firstOfMonth(it.first) }.mapValues { (_, v) -> v.sumOf { it.second } }
    return generateSequence(first) { it.plus(1, DateTimeUnit.MONTH) }.takeWhile { it <= firstOfMonth(today) }.toList().takeLast(MAX_MONTH_BUCKETS)
        .map { StatsBucket(it, byMonth[it] ?: 0, BucketLabel.MONTH) }
}
