package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/library.md: how the collection is filtered, searched and sorted, and which saved works it offers to continue. */
class CollectionTest {
    private fun work(id: String, type: ContentType = ContentType.VIDEO, status: TrackStatus = TrackStatus.CURRENT, title: String = id, tags: List<String> = emptyList(), score: Int? = null, added: Long = 1, progress: Int = 0, total: Int? = null) = TrackedWork("x", id, type, title, status = status, score = score, progress = progress, total = total, addedAtMillis = added, updatedAtMillis = added).withTags(tags)

    private fun opened(id: String, n: Int, at: Long, finished: Boolean = false) = HistoryEntry("x", "$id-$n", ContentType.VIDEO, "E$n", "u", lastWatchedAtMillis = at, finished = finished, entry = EntryRef(id, id, null, null, n.toDouble()))

    private fun List<TrackedWork>.ids(filter: CollectionFilter = CollectionFilter(), sort: TrackSort = TrackSort.UPDATED) = collection(filter, sort).map { it.seriesId }

    @Test fun noFilterKeepsEveryWorkInTheOrderGiven() {
        assertEquals(listOf("b", "a", "c"), listOf(work("b"), work("a", status = TrackStatus.DROPPED), work("c", ContentType.BOOK)).ids())
    }

    @Test fun statusTagAndMediaNarrowTogether() {
        val rows = listOf(
            work("show", tags = listOf("Cozy")),
            work("seen", status = TrackStatus.COMPLETED, tags = listOf("Cozy")),
            work("comic", ContentType.COMIC, tags = listOf("Cozy")),
            work("untagged"),
        )
        assertEquals(listOf("show", "comic", "untagged"), rows.ids(CollectionFilter(status = TrackStatus.CURRENT)))
        assertEquals(listOf("show", "seen", "comic"), rows.ids(CollectionFilter(tag = "Cozy")))
        assertEquals(listOf("comic"), rows.ids(CollectionFilter(family = FeedKind.COMICS)))
        assertEquals(listOf("show"), rows.ids(CollectionFilter(TrackStatus.CURRENT, "Cozy", FeedKind.SERIES)))
    }

    @Test fun everyTypeIsInOneMediaFamilyAndVideosAreSeries() {
        val families = ContentType.entries.associateWith { work("w", it).family }
        assertEquals(FeedKind.SERIES, families[ContentType.VIDEO])
        assertEquals(FeedKind.SERIES, families[ContentType.LIVE])
        assertEquals(FeedKind.BOOKS, families[ContentType.BOOK])
        assertEquals(FeedKind.AUDIOBOOKS, families[ContentType.AUDIOBOOK])
    }

    @Test fun theSearchMatchesEveryWordInTheTitleOrATag() {
        val rows = listOf(work("a", title = "Harbor Lights", tags = listOf("Best adaptations")), work("b", title = "Paper Harbor"), work("c", title = "Lantern Street"))
        assertEquals(listOf("a", "b"), rows.ids(CollectionFilter(query = " harbor ")))
        assertEquals(listOf("a"), rows.ids(CollectionFilter(query = "HARBOR best")))
        assertEquals(emptyList(), rows.ids(CollectionFilter(query = "nothing")))
    }

    @Test fun eachSortOrdersTheWorks() {
        val rows = listOf(work("b", title = "beta", score = 40, added = 3), work("a", title = "Alpha", added = 9), work("c", title = "Gamma", score = 90, added = 5))
        assertEquals(listOf("b", "a", "c"), rows.ids(sort = TrackSort.UPDATED))
        assertEquals(listOf("a", "b", "c"), rows.ids(sort = TrackSort.TITLE))
        assertEquals(listOf("c", "b", "a"), rows.ids(sort = TrackSort.SCORE))
        assertEquals(listOf("a", "c", "b"), rows.ids(sort = TrackSort.ADDED))
    }

    private fun continuing(works: List<TrackedWork>, history: List<HistoryEntry>) = runBlocking {
        val graph = testGraph()
        works.forEach { graph.db.tracked().upsert(it) }
        graph.db.history().insertAll(history)
        graph.tracking.continuing().first()
    }

    @Test fun savedWorksInProgressContinueFromTheirNewestEntryLatestFirst() {
        val found = continuing(
            listOf(work("a"), work("b", status = TrackStatus.REPEATING)),
            listOf(opened("a", 1, at = 10, finished = true), opened("a", 2, at = 20), opened("b", 7, at = 30)),
        )
        assertEquals(listOf("b" to "b-7", "a" to "a-2"), found.map { it.work.seriesId to it.last.itemId })
    }

    @Test fun onlyWorksInProgressWithHistoryContinue() {
        val works = TrackStatus.entries.map { work(it.name, status = it) } + work("never opened")
        val found = continuing(works, TrackStatus.entries.mapIndexed { i, s -> opened(s.name, 1, at = i + 1L) } + opened("not saved", 1, at = 99))
        assertEquals(setOf("CURRENT", "REPEATING"), found.map { it.work.seriesId }.toSet())
    }

    @Test fun aWorkFinishedToItsLastKnownEntryHasNothingToContinue() {
        val found = continuing(
            listOf(work("caught up", progress = 2, total = 2), work("more to go", progress = 1, total = 2), work("again", status = TrackStatus.REPEATING, progress = 2, total = 2), work("open", progress = 2, total = 2)),
            listOf(opened("caught up", 2, at = 4, finished = true), opened("more to go", 1, at = 3, finished = true), opened("again", 1, at = 2, finished = true), opened("open", 3, at = 1)),
        )
        assertEquals(listOf("more to go", "again", "open"), found.map { it.work.seriesId })
    }
}
