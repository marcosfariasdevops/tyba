package io.gitlab.marcosfariasdev.tyba.sharedlogic.history

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BucketLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WatchStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.percentages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.statsReport
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WatchStatsReportTest {
    private fun channel(i: Int, millis: Long) = ChannelStats("rss", "c$i", "C$i", millis, 1, i.toLong())
    private fun stats(days: List<Pair<LocalDate, Long>>, channels: List<ChannelStats> = listOf(channel(1, days.sumOf { it.second }))) = WatchStats(days.sumOf { it.second }, channels.size, channels, days)

    @Test fun allTimeWithOneDayOfHistoryAveragesOverThatDay() {
        val today = LocalDate(2026, 5, 10)
        val r = statsReport(stats(listOf(today to 60_000)), StatsPeriod.ALL, today)
        assertEquals(1, r.spanDays)
        assertEquals(60_000, r.averageMillis)
        assertEquals(listOf(LocalDate(today.year, today.month, 1)), r.buckets.map { it.start })
    }

    @Test fun allTimeSpansFromFirstDay() {
        val today = LocalDate(2026, 5, 10)
        val r = statsReport(stats(listOf(today.minus(3, DateTimeUnit.DAY) to 400_000)), StatsPeriod.ALL, today)
        assertEquals(4, r.spanDays)
        assertEquals(100_000, r.averageMillis)
    }

    @Test fun fixedPeriodAveragesOverItsDays() {
        val today = LocalDate(2026, 5, 10)
        assertEquals(10_000, statsReport(stats(listOf(today to 70_000)), StatsPeriod.WEEK, today).averageMillis)
    }

    @Test fun monthsRollOverYearBoundaryAndSumPerMonth() {
        val today = LocalDate(2026, 2, 15)
        val r = statsReport(stats(listOf(LocalDate(2025, 11, 30) to 5L, LocalDate(2025, 12, 1) to 7L, LocalDate(2025, 12, 31) to 3L, today to 1L)), StatsPeriod.ALL, today)
        assertEquals(listOf(LocalDate(2025, 11, 1), LocalDate(2025, 12, 1), LocalDate(2026, 1, 1), LocalDate(2026, 2, 1)), r.buckets.map { it.start })
        assertEquals(listOf(5L, 10L, 0L, 1L), r.buckets.map { it.watchedMillis })
        assertTrue(r.buckets.all { it.label == BucketLabel.MONTH })
    }

    @Test fun monthSeriesIsCappedAtTwentyFour() {
        val today = LocalDate(2026, 5, 10)
        val r = statsReport(stats(listOf(LocalDate(2020, 1, 1) to 1L)), StatsPeriod.ALL, today)
        assertEquals(24, r.buckets.size)
        assertEquals(LocalDate(2024, 6, 1), r.buckets.first().start)
        assertEquals(LocalDate(2026, 5, 1), r.buckets.last().start)
    }

    @Test fun weekAndMonthAreDailyYearAndAllAreMonthly() {
        val today = LocalDate(2026, 5, 10)
        val s = stats(listOf(today to 1L))
        assertEquals(7, statsReport(s, StatsPeriod.WEEK, today).buckets.size)
        val month = statsReport(s, StatsPeriod.MONTH, today)
        assertTrue(month.daily)
        assertEquals(30, month.buckets.size)
        assertTrue(!statsReport(s, StatsPeriod.YEAR, today).daily)
        assertTrue(!statsReport(s, StatsPeriod.ALL, today).daily)
    }

    @Test fun dayLabelsFollowThePeriod() {
        val today = LocalDate(2026, 5, 10)
        val s = stats(listOf(today to 1L))
        assertTrue(statsReport(s, StatsPeriod.WEEK, today).buckets.all { it.label == BucketLabel.WEEKDAY })
        val labels = statsReport(s, StatsPeriod.MONTH, today).buckets.map { it.label }
        assertEquals(BucketLabel.TODAY, labels.last())
        assertEquals(BucketLabel.DAY_OF_MONTH, labels[labels.size - 6])
        assertEquals(BucketLabel.NONE, labels[labels.size - 2])
    }

    @Test fun percentagesAlwaysSumToOneHundred() {
        assertEquals(listOf(34, 33, 33), percentages(listOf(1, 1, 1)))
        assertEquals(listOf(0, 0), percentages(listOf(0, 0)))
        for (parts in listOf(listOf(1L, 2, 4, 8, 16, 32, 64), listOf(5L, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 6))) {
            assertEquals(100, percentages(parts).sum())
        }
    }

    @Test fun topFiveAndOtherAddUpToOneHundred() {
        val today = LocalDate(2026, 5, 10)
        val channels = (1..8).map { channel(it, (9 - it) * 10L) }
        val r = statsReport(stats(listOf(today to channels.sumOf { it.watchedMillis }), channels), StatsPeriod.WEEK, today)
        assertEquals(6, r.slices.size)
        assertTrue(r.slices.last().isOther)
        assertEquals(channels.drop(5).sumOf { it.watchedMillis }, r.slices.last().watchedMillis)
        assertEquals(100, r.slices.sumOf { it.percent })
        assertEquals(100, r.channelPercents.sum())
        assertEquals(5, statsReport(stats(listOf(today to 1L), channels.take(5)), StatsPeriod.WEEK, today).slices.size)
    }
}
