package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

private data class Row(
    val key: WorkKey?,
    val published: Long?,
    val round: Long = 0,
    val name: String,
)

private const val DAY = 86_400_000L

private fun sub(gap: Long?, family: String? = "VIDEO", kind: SubscriptionKind = SubscriptionKind.CHANNEL, id: String = "c") = Subscription("s", id, "C", uploadGapMillis = gap, family = family, kind = kind)

private fun subs(n: Int, gap: Long?, family: String? = "VIDEO") = List(n) { i -> sub(gap, family, id = "c$i") }

private fun group(
    rows: List<Row>,
    flow: FeedFlow,
    zone: TimeZone = TimeZone.UTC,
) = groupWorks(
    rows,
    flow,
    zone,
    keyOf = { it.key },
    publishedAt = { it.published },
    roundAt = { it.round },
)

/** Grouping unseen entries of one work in the window the feed's flow calls for (#738). */
class WorkGroupsTest {
    @Test fun entriesWithoutAWorkOrASeriesKeyStaySingle() {
        val none = Row(null, 1, name = "channel video")
        val single = Row(WorkKey("s", "a"), 2, name = "chapter")
        val buckets = group(listOf(none, single), FeedFlow.LOW)
        assertEquals(2, buckets.size)
        assertIs<WorkBucket.Single<Row>>(buckets[0])
        assertIs<WorkBucket.Single<Row>>(buckets[1])
    }

    @Test fun lowFlowGroupsEveryUnseenEntryAtItsNewestPosition() {
        val a3 = Row(WorkKey("s", "a"), 30, name = "a3")
        val b1 = Row(WorkKey("s", "b"), 20, name = "b1")
        val a2 = Row(WorkKey("s", "a"), 20, name = "a2")
        val a1 = Row(WorkKey("s", "a"), 10, name = "a1")
        val buckets = group(listOf(a3, b1, a2, a1), FeedFlow.LOW)
        assertEquals(2, buckets.size)
        val first = assertIs<WorkBucket.Group<Row>>(buckets[0])
        assertEquals(WorkKey("s", "a"), first.key)
        assertEquals(listOf("a3", "a2", "a1"), first.entries.map { it.name })
        assertIs<WorkBucket.Single<Row>>(buckets[1])
    }

    @Test fun mediumFlowSplitsByLocalCalendarDay() {
        val day = LocalDate(2026, 1, 2).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        val late = day - 1
        val next = day + DAY
        val rows = listOf(
            Row(WorkKey("s", "a"), next + 10, name = "next-2"),
            Row(WorkKey("s", "a"), next, name = "next-1"),
            Row(WorkKey("s", "a"), day + 20, name = "today-2"),
            Row(WorkKey("s", "a"), day, name = "today-1"),
            Row(WorkKey("s", "a"), late, name = "old"),
        )
        val utc = group(rows, FeedFlow.MEDIUM, TimeZone.UTC)
        assertEquals(listOf(2, 2, 1), utc.map { it.entries.size })
        val first = assertIs<WorkBucket.Group<Row>>(utc[0])
        assertEquals(listOf("next-2", "next-1"), first.entries.map { it.name })
        assertIs<WorkBucket.Single<Row>>(utc[2])

        // why: the same instants are two entries on the previous local day in a zone west of UTC
        val west = TimeZoneContext.System.get("America/Sao_Paulo")
        val local = group(listOf(Row(WorkKey("s", "b"), day + 3 * 3_600_000L, name = "a"), Row(WorkKey("s", "b"), day, name = "b")), FeedFlow.MEDIUM, west)
        assertEquals(2, local.size)
        assertIs<WorkBucket.Single<Row>>(local[0])
        assertIs<WorkBucket.Single<Row>>(local[1])
    }

    @Test fun highFlowSplitsByRefreshRound() {
        val rows = listOf(
            Row(WorkKey("s", "a"), 50, round = 200, name = "r2-2"),
            Row(WorkKey("s", "a"), 40, round = 200, name = "r2-1"),
            Row(WorkKey("s", "a"), 30, round = 100, name = "r1-2"),
            Row(WorkKey("s", "a"), 20, round = 100, name = "r1-1"),
            Row(WorkKey("s", "a"), 10, round = 50, name = "r0"),
        )
        val buckets = group(rows, FeedFlow.HIGH)
        assertEquals(3, buckets.size)
        assertEquals(listOf("r2-2", "r2-1"), assertIs<WorkBucket.Group<Row>>(buckets[0]).entries.map { it.name })
        assertEquals(listOf("r1-2", "r1-1"), assertIs<WorkBucket.Group<Row>>(buckets[1]).entries.map { it.name })
        assertIs<WorkBucket.Single<Row>>(buckets[2])
    }

    @Test fun differentWorksAndSourcesAreSeparate() {
        val rows = listOf(
            Row(WorkKey("s1", "a"), 40, name = "s1-a2"),
            Row(WorkKey("s2", "a"), 30, name = "s2-a2"),
            Row(WorkKey("s1", "b"), 20, name = "s1-b"),
            Row(WorkKey("s1", "a"), 10, name = "s1-a1"),
        )
        val buckets = group(rows, FeedFlow.LOW)
        assertEquals(3, buckets.size)
        assertEquals(listOf("s1-a2", "s1-a1"), assertIs<WorkBucket.Group<Row>>(buckets[0]).entries.map { it.name })
        assertIs<WorkBucket.Single<Row>>(buckets[1])
        assertIs<WorkBucket.Single<Row>>(buckets[2])
    }

    @Test fun feedFlowIsMeasuredFromTheStoredUploadGaps() {
        assertEquals(FeedFlow.LOW, feedFlow(listOf(sub(null, id = "a"), sub(30 * DAY, "COMIC", id = "b"))))
        assertEquals(FeedFlow.LOW, feedFlow(subs(4, DAY)))
        assertEquals(FeedFlow.MEDIUM, feedFlow(subs(10, DAY)))
        assertEquals(FeedFlow.HIGH, feedFlow(subs(25, DAY)))
        // why: rare gaps add little flow, so many of them still leave the feed calm
        assertEquals(FeedFlow.LOW, feedFlow(subs(30, 20 * DAY, "COMIC")))
        assertEquals(FeedFlow.MEDIUM, feedFlow(subs(8, DAY, "COMIC")))
    }

    @Test fun theWindowFollowsTheFlow() {
        assertEquals(WorkWindow.ALL, windowFor(FeedFlow.LOW))
        assertEquals(WorkWindow.DAY, windowFor(FeedFlow.MEDIUM))
        assertEquals(WorkWindow.ROUND, windowFor(FeedFlow.HIGH))
    }
}
