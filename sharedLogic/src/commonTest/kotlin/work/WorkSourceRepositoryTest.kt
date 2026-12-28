package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import androidx.room.execSQL
import androidx.room.useWriterConnection
import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomCover
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlacedEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val NOW = 100L

private fun info(source: String, type: ContentType = ContentType.COMIC) = WorkSourceInfo(WorkKey(source, "s"), "Name $source", "https://$source/s", "https://$source/p", type)

private val a = info("a")
private val b = info("b")
private val c = info("c")
private val d = info("d")

private fun saved(info: WorkSourceInfo) = TrackedWork(info.key.source, info.key.seriesId, info.type, info.name, info.url, info.poster, addedAtMillis = 1, updatedAtMillis = 1)

/** The sources of a work, their homes and what is saved of a work across them (ADR 0030). */
class WorkSourceRepositoryTest {
    private val lib = testGraph(now = NOW)
    private val works: WorkSourceRepository = lib.get()

    private suspend fun sourcesOf(info: WorkSourceInfo) = works.sources(info.key).first()

    private suspend fun homes(): Map<String, String> = lib.db.workSources().listAll().associate { it.source to it.homeSource }

    private suspend fun TestGraph.saved(info: WorkSourceInfo) = db.tracked().get(info.key.source, info.key.seriesId)

    @Test fun aSeriesNeverJoinedHasNoSourcesStored() = runTest {
        assertEquals(emptyList(), sourcesOf(a))
    }

    @Test fun joiningPutsTheOtherAfterTheHome() = runTest {
        assertTrue(works.join(a, b))
        val stored = sourcesOf(a)
        assertEquals(listOf("a" to 0, "b" to 1), stored.map { it.source to it.position })
        assertEquals(mapOf("a" to "a", "b" to "a"), homes())
        assertEquals(b, stored.last().let { WorkSourceInfo(WorkKey(it.source, it.seriesId), it.name, it.url, it.poster, it.type) })
        assertEquals(NOW, stored.last().updatedAtMillis)
        assertEquals(stored, sourcesOf(b), "any source of the work names it")
    }

    @Test fun theSourcesAreObserved() = runTest {
        works.sources(b.key).test {
            assertEquals(emptyList(), awaitItem())
            works.join(a, b)
            assertEquals(listOf("a", "b"), awaitItem().map { it.source })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun joiningAnotherTypeIsRefusedAndWritesNothing() = runTest {
        lib.db.tracked().upsert(saved(a).copy(notes = "x"))
        assertFalse(works.join(info("b", ContentType.BOOK), a))
        assertFalse(works.addSource(a, info("b", ContentType.BOOK)))
        assertEquals(emptyMap(), homes())
        assertNull(lib.saved(b))
    }

    @Test fun aFilmIsNeverASourceOfAWork() = runTest {
        val series = info("a", ContentType.VIDEO)
        val film = info("b", ContentType.VIDEO).run { copy(key = key.copy(seriesId = filmId("v"))) }
        lib.db.tracked().insertAll(listOf(saved(series), saved(film)))
        assertFalse(works.join(series, film))
        assertFalse(works.join(film, series))
        assertFalse(works.addSource(series, film))
        assertFalse(works.addSource(film, series))
        assertEquals(emptyMap(), homes())
        assertEquals(listOf(saved(series), saved(film)), lib.db.tracked().list().sortedBy { it.source })
    }

    @Test fun joiningTwoWorksMovesEverySource() = runTest {
        works.join(a, b)
        works.join(c, d)
        assertTrue(works.join(b, d), "a source stands for its work")
        assertEquals(mapOf("a" to "a", "b" to "a", "c" to "a", "d" to "a"), homes())
        assertEquals(listOf("a", "b", "c", "d"), sourcesOf(a).map { it.source })
        assertTrue(works.join(d, a), "already one work")
        assertEquals("a", homes().getValue("d"))
    }

    @Test fun theHomeWinsAndItsEmptyFieldsFillFromTheOther() = runTest {
        lib.db.tracked().upsert(saved(a).copy(status = TrackStatus.CURRENT, progress = 3, startedOn = "2024-05-01", notes = "mine", updatedAtMillis = 5).withTags(listOf("x", "y")))
        val other = saved(b).copy(status = TrackStatus.COMPLETED, score = 80, progress = 9, total = 12, startedOn = "2023-01-01", finishedOn = "2024-01-01", notes = "mine\n\ntheirs").withTags(listOf("y", "z"))
        lib.db.tracked().upsert(other)
        works.join(a, b)
        val row = checkNotNull(lib.saved(a))
        assertEquals(TrackStatus.CURRENT, row.status)
        assertEquals(80, row.score)
        assertEquals(9, row.progress)
        assertEquals(12, row.total)
        assertEquals("2023-01-01", row.startedOn)
        assertEquals("2024-01-01", row.finishedOn)
        assertEquals("mine\n\ntheirs", row.notes)
        assertEquals(listOf("x", "y", "z"), row.tagList)
        assertEquals("Name a", row.title)
        assertEquals(NOW, row.updatedAtMillis)
        assertEquals(other, lib.saved(b), "the joined source keeps its own row")
    }

    @Test fun theHomesOwnScoreAndDatesStay() = runTest {
        lib.db.tracked().upsert(saved(a).copy(score = 60, startedOn = "2022-01-01", finishedOn = "2022-02-01", total = 10))
        lib.db.tracked().upsert(saved(b).copy(score = 80, startedOn = "2023-01-01", finishedOn = "2023-02-01", total = 12))
        works.join(a, b)
        val row = checkNotNull(lib.saved(a))
        assertEquals(listOf<Any?>(60, "2022-01-01", "2022-02-01", 10), listOf(row.score, row.startedOn, row.finishedOn, row.total))
    }

    @Test fun aHomeThatWasNotSavedTakesTheOthersState() = runTest {
        lib.db.tracked().upsert(saved(b).copy(status = TrackStatus.PAUSED, score = 80, notes = "n"))
        works.join(a, b)
        val row = checkNotNull(lib.saved(a))
        assertEquals(listOf<Any?>(TrackStatus.PAUSED, 80, "n", "Name a", "https://a/s", "https://a/p"), listOf(row.status, row.score, row.notes, row.title, row.url, row.poster))
    }

    @Test fun removingAJoinedSourceGivesItsOwnRowsBack() = runTest {
        val own = saved(b).copy(status = TrackStatus.DROPPED, notes = "theirs")
        lib.db.tracked().upsert(saved(a))
        lib.db.tracked().upsert(own)
        works.join(a, b)
        works.removeSource(a.key, b.key)
        assertEquals(listOf("a"), sourcesOf(a).map { it.source })
        assertEquals(emptyList(), sourcesOf(b))
        assertEquals(own, lib.saved(b))
    }

    @Test fun removingTheOnlySourceOrOneOfAnotherWorkDoesNothing() = runTest {
        works.join(a, b)
        works.removeSource(c.key, b.key)
        works.removeSource(a.key, c.key)
        assertEquals(mapOf("a" to "a", "b" to "a"), homes())
        works.removeSource(a.key, b.key)
        works.removeSource(a.key, a.key)
        assertEquals(mapOf("a" to "a"), homes())
    }

    private suspend fun fillHome() {
        val db = lib.db
        db.tracked().upsert(saved(a).copy(status = TrackStatus.CURRENT, score = 70, progress = 5, notes = "n"))
        db.seriesGrouping().upsert(SeriesGrouping("a", "s", 20, true, 1))
        db.customVolumes().upsert(CustomVolume("a", "s", "v", "Vol", 0, 1.0, 5.0, listOf("a-1"), 1))
        db.customVolumes().upsert(CustomVolume("c", "s", "old", "Hidden", 0))
        db.customCovers().upsert(CustomCover("a", "s", byteArrayOf(1, 2), 1))
        db.trackerRecords().upsertAll(listOf(TrackerRecord("a", "s", "anilist", "r", 5, "T", "http://t", 2, 7.5, 12.0, 30, null, null, 1)))
        lib.tracking.setExternalId(LocalKeys.tracked("a", "s"), "anilist", "42")
        lib.tracking.setExternalId(LocalKeys.entry("a", "a-1"), "anilist", "43")
    }

    @Test fun removingTheHomeMovesTheStateToTheNextSource() = runTest {
        fillHome()
        works.join(a, b)
        works.addSource(a, c)
        works.reorder(a.key, listOf(c.key, a.key, b.key))
        works.removeSource(a.key, a.key)

        assertEquals(mapOf("b" to "c", "c" to "c"), homes())
        val db = lib.db
        assertNull(lib.saved(a))
        val row = checkNotNull(lib.saved(c))
        assertEquals(listOf<Any?>(TrackStatus.CURRENT, 70, 5, "n", "Name c", "https://c/s", NOW), listOf(row.status, row.score, row.progress, row.notes, row.title, row.url, row.updatedAtMillis))
        assertEquals(listOf(SeriesGrouping("c", "s", 20, true, NOW)), db.seriesGrouping().listAll())
        assertEquals(listOf(CustomVolume("c", "s", "v", "Vol", 0, 1.0, 5.0, listOf("a-1"), NOW)), db.customVolumes().listAll())
        assertNull(db.customCovers().image("a", "s"))
        assertContentEquals(byteArrayOf(1, 2), db.customCovers().image("c", "s"))
        assertEquals(listOf("c" to "r"), db.trackerRecords().list().map { it.source to it.remoteId })
        assertEquals(setOf("tracked|c|s" to "42", "entry|a|a-1" to "43"), db.externalIds().list().map { it.localKey to it.id }.toSet())
    }

    @Test fun removingAHomeWithoutGroupsKeepsTheOnesOfTheNext() = runTest {
        lib.db.customVolumes().upsert(CustomVolume("b", "s", "v", "Own", 0))
        works.join(a, b)
        works.removeSource(a.key, a.key)
        assertEquals(listOf("Own"), lib.db.customVolumes().list("b", "s").map { it.title })
    }

    @Test fun theHomeGoesWithItsStateOrNotAtAll() = runTest {
        fillHome()
        works.join(a, b)
        lib.db.useWriterConnection { it.execSQL("CREATE TRIGGER stop BEFORE DELETE ON external_ids BEGIN SELECT RAISE(ABORT, 'stopped'); END") }
        assertFails { works.removeSource(a.key, a.key) }
        assertEquals(mapOf("a" to "a", "b" to "a"), homes())
        assertEquals(TrackStatus.CURRENT, lib.saved(a)?.status)
        assertNull(lib.saved(b))
    }

    @Test fun addingASourceTakesItOutOfItsOldWork() = runTest {
        works.join(b, c)
        assertTrue(works.addSource(a, c))
        assertEquals(mapOf("a" to "a", "c" to "a", "b" to "b"), homes())
        works.join(b, d)
        works.addSource(a, b)
        assertEquals(mapOf("a" to "a", "b" to "a", "c" to "a", "d" to "d"), homes())
    }

    @Test fun reorderPutsTheSourcesItLeavesOutLast() = runTest {
        works.join(a, b)
        works.addSource(a, c)
        works.reorder(a.key, listOf(c.key, a.key, info("gone").key))
        assertEquals(listOf("c" to 0, "a" to 1, "b" to 2), sourcesOf(a).map { it.source to it.position })
        assertEquals("a", homes().getValue("c"), "the order does not move the home")
    }

    @Test fun anEntryIsPlacedKeptApartAndPutBack() = runTest {
        val entry = EntryKey("a", "e1")
        works.placeEntry(entry, "s", EntryPlace(2, 3.5))
        assertEquals(listOf(PlacedEntry("a", "e1", "s", 2, 3.5, NOW)), lib.db.entryPlaces().listAll())
        works.placeEntry(entry, "s", EntryPlace(null, null))
        assertEquals(listOf(PlacedEntry("a", "e1", "s", null, null, NOW)), lib.db.entryPlaces().listAll())
        works.clearPlace(entry)
        assertEquals(emptyList(), lib.db.entryPlaces().listAll())
    }
}
