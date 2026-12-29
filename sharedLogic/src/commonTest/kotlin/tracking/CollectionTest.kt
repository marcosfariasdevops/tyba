package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.Tag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CACHE_KEEP_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.pruneCaches
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/library.md: how the collection is sorted, what it knows of a saved work, and what it offers to continue. */
class CollectionTest {
    private fun work(id: String, type: ContentType = ContentType.VIDEO, status: TrackStatus = TrackStatus.CURRENT, title: String = id, tags: List<String> = emptyList(), score: Int? = null, added: Long = 1, progress: Int = 0, total: Int? = null) = TrackedWork("x", id, type, title, status = status, score = score, progress = progress, total = total, addedAtMillis = added, updatedAtMillis = added).withTags(tags)

    private fun opened(id: String, n: Int, at: Long, finished: Boolean = false) = HistoryEntry("x", "$id-$n", ContentType.VIDEO, "E$n", "u", lastWatchedAtMillis = at, finished = finished, entry = EntryRef(id, id, null, null, n.toDouble()))

    @Test fun everyTypeIsInOneMediaFamilyAndVideosAreSeries() {
        val families = ContentType.entries.associateWith { work("w", it).family }
        assertEquals(FeedKind.SERIES, families[ContentType.VIDEO])
        assertEquals(FeedKind.SERIES, families[ContentType.LIVE])
        assertEquals(FeedKind.BOOKS, families[ContentType.BOOK])
        assertEquals(FeedKind.AUDIOBOOKS, families[ContentType.AUDIOBOOK])
    }

    @Test fun eachSortOrdersTheWorksAndTiesKeepTheirOrder() {
        val rows = listOf(work("b", title = "beta", score = 40, added = 3), work("a", title = "Alpha", added = 9), work("c", title = "Gamma", score = 90, added = 5), work("d", title = "ALPHA", added = 5))
        fun ids(sort: TrackSort) = rows.inOrder(sort).map { it.seriesId }
        assertEquals(listOf("b", "a", "c", "d"), ids(TrackSort.UPDATED))
        assertEquals(listOf("a", "d", "b", "c"), ids(TrackSort.TITLE))
        assertEquals(listOf("c", "b", "a", "d"), ids(TrackSort.SCORE))
        assertEquals(listOf("a", "c", "d", "b"), ids(TrackSort.ADDED))
    }

    private suspend fun TestGraph.seed(works: List<TrackedWork>, history: List<HistoryEntry>) {
        works.forEach { db.tracked().upsert(it) }
        db.history().insertAll(history)
    }

    private suspend fun TestGraph.cache(id: String, entries: Int? = null, rating: ContentRating? = null) = sourceCalls.write(CacheEntry.series("x", id), Series(id, id, "u", sections = listOf(Section("s", "S", entryCount = entries)), contentRating = rating))

    private fun continuing(works: List<TrackedWork>, history: List<HistoryEntry>) = runBlocking {
        val graph = testGraph()
        graph.seed(works, history)
        graph.tracking.savedWorks().first().continuing
    }

    private val listened = listOf(ContentType.MUSIC, ContentType.PODCAST, ContentType.AUDIOBOOK)

    private val minute = 60_000L

    private fun heard(id: String, type: ContentType, at: Long = 1, position: Long = 20 * minute, length: Long = 60 * minute, part: Int? = null, parts: Int? = null, source: String = "x") = HistoryEntry(source, id, type, id, "u", positionMillis = position, durationMillis = length, lastWatchedAtMillis = at, partId = part?.toString(), partIndex = part, partCount = parts)

    @Test fun savedWorksInProgressContinueFromTheirNewestEntryLatestFirst() {
        val found = continuing(
            listOf(work("a"), work("b", status = TrackStatus.REPEATING)),
            listOf(opened("a", 1, at = 10, finished = true), opened("a", 2, at = 20), opened("b", 7, at = 30)),
        )
        assertEquals(listOf("b" to "b-7", "a" to "a-2"), found.map { it.work?.seriesId to it.last.itemId })
    }

    @Test fun onlyWorksInProgressWithHistoryContinue() {
        val works = TrackStatus.entries.map { work(it.name, status = it) } + work("never opened")
        val found = continuing(works, TrackStatus.entries.mapIndexed { i, s -> opened(s.name, 1, at = i + 1L) } + opened("not saved", 1, at = 99))
        assertEquals(setOf("CURRENT", "REPEATING"), found.map { it.work?.seriesId }.toSet())
    }

    @Test fun aWorkSetAsideKeepsTheEntryItWasLeftAt() = runBlocking<Unit> {
        val graph = testGraph()
        graph.db.history().insertAll(TrackStatus.entries.flatMap { listOf(opened(it.name, 1, at = 1), opened(it.name, 2, at = 2)) })
        TrackStatus.entries.forEach { graph.tracking.save(work(it.name, status = it)) }
        val left = graph.tracking.savedWorks().first().reading
        assertEquals(setOf("CURRENT", "PAUSED", "DROPPED", "REPEATING"), left.keys.map { it.creatorId }.toSet())
        assertTrue(left.all { (key, entry) -> key.source == "x" && entry.itemId == "${key.creatorId}-2" })
    }

    @Test fun aWorkFinishedToItsLastKnownEntryHasNothingToContinue() {
        val found = continuing(
            listOf(work("caught up", progress = 2, total = 2), work("more to go", progress = 1, total = 2), work("again", status = TrackStatus.REPEATING, progress = 2, total = 2), work("open", progress = 2, total = 2)),
            listOf(opened("caught up", 2, at = 4, finished = true), opened("more to go", 1, at = 3, finished = true), opened("again", 1, at = 2, finished = true), opened("open", 3, at = 1)),
        )
        assertEquals(listOf("more to go", "again", "open"), found.map { it.work?.seriesId })
    }

    @Test fun aCaughtUpWorkContinuesOnceItsSourceListsANewEntry() = runBlocking<Unit> {
        val graph = testGraph()
        graph.seed(listOf(work("a", progress = 10, total = 10)), listOf(opened("a", 10, at = 1, finished = true)))
        graph.cache("a", entries = 10)
        assertEquals(emptyList(), graph.tracking.savedWorks().first().continuing)
        graph.cache("a", entries = 11)
        val saved = graph.tracking.savedWorks().first()
        assertEquals(listOf("a"), saved.continuing.map { it.work?.seriesId })
        assertEquals(11, saved.works.single().total)
    }

    @Test fun aWorkOfSeveralSourcesIsListedOnceWithTheirNumberAndTheLongestList() = runBlocking<Unit> {
        val graph = testGraph()
        graph.seed(listOf(work("a", progress = 7), work("b"), work("c")), emptyList())
        graph.cache("a", entries = 7)
        graph.cache("b", entries = 13)
        fun info(id: String) = WorkSourceInfo(WorkKey("x", id), id, "u", null, ContentType.VIDEO)
        graph.get<WorkSourceRepository>().join(info("a"), info("b"))
        val saved = graph.tracking.savedWorks().first()
        assertEquals(mapOf("a" to 13, "c" to null), saved.works.associate { it.seriesId to it.total })
        assertEquals(mapOf(SubKey("x", "a") to 2), saved.sources)
    }

    private suspend fun TestGraph.join(home: String, other: String) {
        fun info(id: String) = WorkSourceInfo(WorkKey("x", id), id, "u", null, ContentType.VIDEO)
        get<WorkSourceRepository>().join(info(home), info(other))
    }

    /** The total and whether it continues, of a work joined from "a" and "b" that list [a] and [b] entries, with [progress] finished. */
    private fun joined(progress: Int, a: Int?, b: Int?) = runBlocking {
        val graph = testGraph()
        graph.seed(listOf(work("a", progress = progress), work("b")), listOf(opened("a", 1, at = 1, finished = true)))
        graph.cache("a", entries = a)
        graph.cache("b", entries = b)
        graph.join("a", "b")
        val saved = graph.tracking.savedWorks().first()
        saved.works.single { it.seriesId == "a" }.total to saved.continuing.isNotEmpty()
    }

    @Test fun aJoinedWorkReadPastItsLongestSourceHasNoKnownTotalAndContinues() {
        assertEquals(null to true, joined(progress = 14, a = 13, b = 13))
    }

    @Test fun aJoinedWorkReadToTheLongestCountHasNoKnownTotalWhileASourceGivesNone() {
        assertEquals(null to true, joined(progress = 13, a = 13, b = null))
        assertEquals(null to true, joined(progress = 13, a = null, b = 13))
        assertEquals(13 to true, joined(progress = 12, a = 13, b = null))
        assertEquals(13 to false, joined(progress = 13, a = 13, b = 7))
    }

    @Test fun musicPodcastsAndAudiobooksOfNoSavedWorkContinueWhereTheyStopped() {
        listened.forEach { type ->
            val item = continuing(emptyList(), listOf(heard("item", type))).single()
            assertEquals("item", item.last.itemId, type.name)
            assertNull(item.work, type.name)
        }
        assertEquals(emptyList(), continuing(emptyList(), (ContentType.entries - listened.toSet()).map { heard(it.name, it) }))
    }

    @Test fun anItemWithNoPlaceToResumeDoesNotContinue() {
        val rows = listOf(
            heard("song", ContentType.MUSIC, position = 2 * minute, length = 4 * minute),
            heard("just started", ContentType.PODCAST, position = 5_000),
            heard("at the end", ContentType.PODCAST, position = 58 * minute),
            heard("finished", ContentType.AUDIOBOOK).copy(finished = true),
            heard("first song of an album", ContentType.MUSIC, position = minute, length = 4 * minute, part = 1, parts = 9),
        )
        assertEquals(emptyList(), continuing(emptyList(), rows))
    }

    @Test fun anAlbumOrAnAudiobookContinuesFromALaterPart() {
        val rows = listOf(
            heard("album", ContentType.MUSIC, at = 3, position = 0, length = 4 * minute, part = 4, parts = 9),
            heard("book", ContentType.AUDIOBOOK, at = 2, position = 0, part = 2, parts = 12),
            heard("first chapter done", ContentType.AUDIOBOOK, at = 1, position = 60 * minute, part = 1, parts = 12),
        )
        assertEquals(listOf("album", "book", "first chapter done"), continuing(emptyList(), rows).map { it.last.itemId })
    }

    @Test fun itemsAndSavedWorksContinueTogetherLatestFirstAndAnItemOnce() {
        val mine = heard("chapter", ContentType.AUDIOBOOK, at = 40).copy(entry = EntryRef("planned", "planned", null, null, 1.0))
        val found = continuing(
            listOf(work("a"), work("planned", ContentType.AUDIOBOOK, TrackStatus.PLANNED)),
            listOf(opened("a", 1, at = 20), heard("newer", ContentType.PODCAST, at = 30), heard("copy", ContentType.PODCAST, at = 30, source = "y"), heard("older", ContentType.MUSIC, at = 10), mine),
        )
        assertEquals(listOf(null, "a", null), found.map { it.work?.seriesId })
        assertEquals(listOf(30L, 20L, 10L), found.map { it.last.lastWatchedAtMillis })
    }

    // why: every history write reads these rows again while the Library shows, and most of what was heard once has nothing to resume
    @Test fun onlyRowsThatMayResumeAreReadFromHistory() = runBlocking<Unit> {
        val graph = testGraph()
        graph.seed(
            emptyList(),
            listOf(
                heard("song", ContentType.MUSIC, at = 9, position = 2 * minute, length = 4 * minute),
                heard("just started", ContentType.PODCAST, at = 8, position = 5_000),
                heard("never started", ContentType.MUSIC, at = 7, position = 0, length = 4 * minute, part = 1, parts = 9),
                heard("show", ContentType.PODCAST, at = 6),
                heard("live set", ContentType.MUSIC, at = 5).copy(durationMillis = null),
                heard("later song", ContentType.MUSIC, at = 4, position = 0, length = 4 * minute, part = 4, parts = 9),
                heard("first song done", ContentType.MUSIC, at = 3, position = 4 * minute, length = 4 * minute, part = 1, parts = 9),
            ),
        )
        assertEquals(listOf("show", "live set", "later song", "first song done"), graph.db.history().observeUnsavedListening().first().map { it.itemId })
    }

    @Test fun aWorksRatingIsItsSeriesOrElseTheStrictestOfItsHistory() = runBlocking<Unit> {
        val graph = testGraph()
        graph.seed(
            listOf(work("rated"), work("opened"), work("unknown")),
            listOf(
                opened("rated", 1, at = 1).copy(contentRating = ContentRating.PORNOGRAPHIC),
                opened("opened", 1, at = 1).copy(contentRating = ContentRating.EROTICA),
                opened("opened", 2, at = 2).copy(contentRating = ContentRating.SAFE),
            ),
        )
        graph.cache("rated", rating = ContentRating.SUGGESTIVE)
        graph.cache("unknown")
        assertEquals(mapOf(SubKey("x", "rated") to ContentRating.SUGGESTIVE, SubKey("x", "opened") to ContentRating.EROTICA), graph.tracking.savedWorks().first().ratings)
    }

    // why: a saved work nobody follows is not refreshed, and without its cached series the content gate would no longer know its rating
    @Test fun aWorksGenresAreItsSeriesOrElseItsTagsAndTheDayIsTheClocks() = runBlocking<Unit> {
        val noon = 1_798_372_800_000L
        val graph = testGraph(now = noon)
        graph.seed(listOf(work("both"), work("tagged"), work("bare"), work("unknown")), emptyList())
        fun series(id: String, genres: List<String> = emptyList(), tags: List<Tag> = emptyList()) = Series(id, id, "u", genres = genres, tags = tags)
        graph.sourceCalls.write(CacheEntry.series("x", "both"), series("both", listOf("Romance", "Drama"), listOf(Tag("1", "Beach"))))
        graph.sourceCalls.write(CacheEntry.series("x", "tagged"), series("tagged", tags = listOf(Tag("1", "Beach"))))
        graph.sourceCalls.write(CacheEntry.series("x", "bare"), series("bare"))
        val saved = graph.tracking.savedWorks().first()
        assertEquals(mapOf(SubKey("x", "both") to listOf("Romance", "Drama"), SubKey("x", "tagged") to listOf("Beach")), saved.genres)
        assertEquals(localDateOf(noon, systemTimeZone()), saved.today)
    }

    @Test fun aSavedWorkKeepsItsCachedSeriesWhenItIsUnfollowedOrOld() = runBlocking<Unit> {
        var now = 1L
        val graph = testGraph(clock = { now })
        graph.db.tracked().upsert(work("saved"))
        listOf("saved", "other").forEach { graph.cache(it, rating = ContentRating.EROTICA) }
        listOf("saved", "other").forEach { graph.subscriptions.remove("x", it) }
        assertNotNull(graph.sourceCalls.read(CacheEntry.series("x", "saved")))
        assertNull(graph.sourceCalls.read(CacheEntry.series("x", "other")))
        now += CACHE_KEEP_MILLIS + 1
        pruneCaches(graph.db.channelCache(), graph.db.textVariants(), graph.cacheDir, graph.ioDispatcher, now)
        assertNotNull(graph.sourceCalls.read(CacheEntry.series("x", "saved")))
    }
}
