package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomCover
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TorrentRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LocalKeys
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val S = "s"

private fun source(name: String, type: ContentType = ContentType.COMIC) = WorkSourceInfo(WorkKey(name, S), "Name $name", "https://$name/s", "https://$name/p", type)

private val a = source("a")
private val b = source("b")
private val c = source("c")

/** What is saved of a work is the same whichever of its sources it is asked for or changed through (ADR 0030). */
class WorkStateTest {
    private val lib = testGraph(now = 100)
    private val db = lib.db
    private val works: WorkSourceRepository = lib.get()

    // why: past the first bytes that tell the image's type, so two covers differ
    private fun png(n: Int) = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, n.toByte())

    private fun row(source: String, status: TrackStatus = TrackStatus.CURRENT) = TrackedWork(source, S, ContentType.COMIC, "Row $source", status = status, addedAtMillis = 1, updatedAtMillis = 1)

    private fun chapter(source: String, number: Int, section: Int? = null, id: String = "$source$number") = PlayItem(source, id, ContentType.COMIC, "Ch $number", "https://$source/$id", entry = EntryRef(S, "Series $source", section?.toString(), section, number.toDouble()))

    private suspend fun read(vararg items: PlayItem) = items.forEach { lib.history.markWatched(it) }

    private suspend fun home() = db.tracked().get("a", S)

    private suspend fun progress() = home()?.progress

    @Test fun aWorkIsTrackedThroughAnyOfItsSources() = runTest {
        works.join(a, b)
        lib.tracking.save(lib.tracking.newWork("b", Series(S, "Series b", "https://b/s", type = ContentType.COMIC)).copy(score = 70, notes = "n"))
        assertNull(db.tracked().get("b", S))
        val saved = assertNotNull(lib.tracking.work("b", S).first())
        assertEquals(listOf<Any?>("a", "Name a", "https://a/s", 70, "n"), listOf(saved.source, saved.title, saved.url, saved.score, saved.notes))
        assertEquals(saved, lib.tracking.work("a", S).first())

        lib.tracking.setStatus("b", S, TrackStatus.PAUSED)
        assertEquals(TrackStatus.PAUSED, home()?.status)
    }

    @Test fun aWorkIsListedOnceWhateverItsSourcesHadSaved() = runTest {
        db.tracked().upsert(row("a"))
        db.tracked().upsert(row("b"))
        works.join(a, b)
        assertEquals(listOf("a"), lib.tracking.works().first().map { it.source })
        assertEquals(listOf("a"), lib.tracking.savedWorks().first().works.map { it.source })
        works.removeSource(a.key, b.key)
        assertEquals(setOf("a", "b"), lib.tracking.works().first().map { it.source }.toSet())
    }

    @Test fun untrackingAWorkLeavesNothingOfItSavedUnderAnySource() = runTest {
        db.tracked().upsert(row("a"))
        db.tracked().upsert(row("b"))
        db.trackerRecords().upsertAll(listOf(record("a", "1"), record("b", "2")))
        works.join(a, b)
        lib.tracking.untrack("b", S)
        assertEquals(emptyList(), db.tracked().list())
        assertEquals(emptyList(), db.trackerRecords().list())
        works.removeSource(a.key, b.key)
        assertEquals(emptyList(), lib.tracking.works().first())
    }

    @Test fun anEntryReadOnTwoSourcesCountsOnce() = runTest {
        works.join(a, b)
        read(chapter("a", 1), chapter("a", 2), chapter("b", 2), chapter("b", 3))
        assertEquals(3, progress())
        assertNull(db.tracked().get("b", S), "the work is saved under its home only")
        lib.history.markUnwatched("a", "a2")
        assertEquals(2, progress(), "it is one entry, so it is read on no source any more")
        assertEquals(listOf("b2" to false, "b3" to true), db.history().list().filter { it.source == "b" }.map { it.itemId to it.finished }.sortedBy { it.first })
    }

    @Test fun theSameNumberInTwoSectionsIsTwoEntries() = runTest {
        works.join(a, b)
        read(chapter("a", 1, section = 1, id = "a-1-1"), chapter("b", 1, section = 2, id = "b-2-1"), chapter("b", 1, section = 1, id = "b-1-1"))
        assertEquals(2, progress())
    }

    @Test fun anEntryPlacedByHandCountsWhereItWasPut() = runTest {
        works.join(a, b)
        read(chapter("a", 1), chapter("b", 10))
        assertEquals(2, progress())
        works.placeEntry(EntryKey("b", "b10"), S, EntryPlace(null, 1.0))
        lib.tracking.recountTracked("b", S)
        assertEquals(1, progress())
    }

    @Test fun placingAnEntryAndPuttingItBackCountAgain() = runTest {
        works.join(a, b)
        read(chapter("a", 1), chapter("b", 10))
        works.placeEntry(EntryKey("b", "b10"), S, EntryPlace(null, 1.0))
        assertEquals(1, progress())
        works.clearPlace(EntryKey("b", "b10"))
        assertEquals(2, progress())
    }

    @Test fun aMarkIsHandedOnWithItsSection() = runTest {
        read(chapter("a", 1, section = 1, id = "v1"), chapter("a", 1, section = 2, id = "v2"), chapter("a", 2, section = 2, id = "v2-2"))
        works.join(a, b)
        works.removeSource(a.key, a.key)
        assertEquals(setOf<Pair<Int?, Double?>>(1 to 1.0, 2 to 1.0, 2 to 2.0), db.pendingProgress().forWork("b", S).map { it.section to it.number }.toSet())
    }

    @Test fun aWorkSavedFromAnotherSourceHasTheEntriesOfItsHome() = runTest {
        lib.sourceCalls.write(CacheEntry.series("a", S), Series(S, "A", "", type = ContentType.COMIC, ongoing = true, sections = listOf(Section("1", "1", null, 12))))
        works.join(a, b)
        lib.tracking.save(lib.tracking.newWork("b", Series(S, "B", "", type = ContentType.COMIC, ongoing = false, sections = listOf(Section("1", "1", null, 5)))))
        assertEquals(listOf<Any?>(12, true), listOf(home()?.total, home()?.ongoing))
    }

    @Test fun aWorkNeverCountsLessThanOneOfItsSources() = runTest {
        // why: two translations of one chapter count twice on a source alone, and joining another must not take that away
        read(chapter("a", 1, id = "en"), chapter("a", 1, id = "pt"))
        assertEquals(2, progress())
        works.join(a, b)
        read(chapter("b", 1))
        assertEquals(2, progress())
    }

    @Test fun importedMarksOfAnySourceCount() = runTest {
        works.join(a, b)
        db.pendingProgress().insertAll(listOf(pending("b", 1.0), pending("b", 5.0)))
        read(chapter("a", 1))
        assertEquals(2, progress())
    }

    @Test fun joiningCountsWhatBothSourcesHadRead() = runTest {
        read(chapter("a", 1), chapter("a", 2), chapter("b", 2), chapter("b", 3))
        assertEquals(2, progress())
        works.join(a, b)
        assertEquals(3, progress())
    }

    @Test fun whatIsReadOnAnotherSourceMovesTheWorksStatus() = runTest {
        db.tracked().upsert(row("a", TrackStatus.PAUSED))
        lib.sourceCalls.write(CacheEntry.series("a", S), Series(S, "A", "", type = ContentType.COMIC, ongoing = false, sections = listOf(Section("1", "1", null, 3))))
        lib.sourceCalls.write(CacheEntry.series("b", S), Series(S, "B", "", type = ContentType.COMIC, ongoing = false, sections = listOf(Section("1", "1", null, 2))))
        works.join(a, b)
        read(chapter("b", 1), chapter("b", 2))
        assertEquals(listOf<Any?>(TrackStatus.CURRENT, 2, 3), home().let { listOf(it?.status, it?.progress, it?.total) }, "the other source lists only two")
        read(chapter("a", 3))
        assertEquals(TrackStatus.COMPLETED, home()?.status)
    }

    @Test fun removingASourceKeepsTheProgressOfTheWork() = runTest {
        read(chapter("a", 1), chapter("a", 2), chapter("a", 3), chapter("b", 3), chapter("b", 4))
        works.join(a, b)
        works.removeSource(a.key, a.key)
        assertEquals(setOf(1.0, 2.0), db.pendingProgress().forWork("b", S).filter { it.finished }.map { it.number }.toSet(), "the marks wait for the chapters of the next source")
        read(chapter("b", 5))
        assertEquals(5, db.tracked().get("b", S)?.progress)
        assertEquals(3, db.history().list().count { it.source == "a" }, "the history stays with the source")
    }

    @Test fun aNumberSomeSourceGivesNoSectionIsNotHandedOnWhenTwoSectionsHaveIt() = runTest {
        read(chapter("a", 1, section = 1, id = "v1"), chapter("a", 1, section = 2, id = "v2"), chapter("a", 1, id = "loose"))
        works.join(a, b)
        works.removeSource(a.key, a.key)
        assertEquals(setOf<Int?>(1, 2), db.pendingProgress().forWork("b", S).map { it.section }.toSet(), "chapter 1 of no section could be either")
    }

    @Test fun marksOfAVideoAreHandedOnWithTheirSeason() = runTest {
        val video = source("a", ContentType.VIDEO)
        read(chapter("a", 3, section = 2).copy(type = ContentType.VIDEO))
        works.join(video, source("b", ContentType.VIDEO))
        works.removeSource(a.key, a.key)
        assertEquals(listOf<Pair<Int?, Double?>>(2 to 3.0), db.pendingProgress().list().map { it.section to it.number })
    }

    @Test fun aSourceTakenOutCountsWhatWasReadOnItMeanwhile() = runTest {
        read(chapter("a", 1), chapter("b", 1))
        works.join(a, b)
        read(chapter("b", 2))
        works.removeSource(a.key, b.key)
        assertEquals(2, db.tracked().get("b", S)?.progress)
        lib.tracking.recountTracked("a", S)
        assertEquals(2, progress())
    }

    @Test fun whatWasOpenedLastOnAnySourceIsWhatContinues() = runTest {
        db.tracked().upsert(row("a"))
        works.join(a, b)
        val opened = chapter("b", 2)
        db.history().upsert(HistoryEntry("b", "b2", ContentType.COMIC, "Ch 2", "", null, null, null, positionMillis = 3, lastWatchedAtMillis = 50, entry = opened.entry, contentRating = ContentRating.EROTICA))
        val saved = lib.tracking.savedWorks().first()
        assertEquals(listOf("b2" to "a"), saved.continuing.map { it.last.itemId to it.work?.source })
        assertEquals("b2", saved.reading[SubKey("a", S)]?.itemId)
        assertEquals(ContentRating.EROTICA, saved.ratings[SubKey("a", S)])
        assertEquals("a", saved.bySeries[SubKey("b", S)]?.source, "a card of any source finds the work")
    }

    @Test fun listeningToAnySourceOfASavedWorkIsNotAnItemOfItsOwn() = runTest {
        db.tracked().upsert(row("a").copy(type = ContentType.AUDIOBOOK))
        works.join(source("a", ContentType.AUDIOBOOK), source("b", ContentType.AUDIOBOOK))
        db.history().upsert(HistoryEntry("b", "b1", ContentType.AUDIOBOOK, "1", "", null, null, null, positionMillis = 600_000, durationMillis = 3_600_000, lastWatchedAtMillis = 50, entry = EntryRef(S, "S", number = 1.0)))
        assertEquals(emptyList(), db.history().observeUnsavedListening().first())
    }

    @Test fun theFirstRunSavesAWorkOnce() = runTest {
        works.join(a, b)
        val read = listOf("a" to 1, "b" to 1, "b" to 2).map { (s, n) -> HistoryEntry(s, "$s$n", ContentType.COMIC, "Ch $n", "", null, null, null, lastWatchedAtMillis = n.toLong(), finished = true, entry = chapter(s, n).entry) }
        db.history().insertAll(read)
        lib.tracking.seedOnce()
        assertEquals(listOf("a" to 2), db.tracked().list().map { it.source to it.progress })
    }

    @Test fun groupsAreTheWorks() = runTest {
        works.join(a, b)
        lib.seriesRepository.setGrouping("b", S, 20, overSource = true)
        assertEquals(20, lib.seriesRepository.grouping("a", S).first()?.blockSize)
        assertEquals(20, lib.seriesRepository.grouping("b", S).first()?.blockSize)
        val volume = lib.seriesRepository.addCustomVolume("b", S, "One", 1.0, 5.0)
        assertEquals("a", volume.source)
        lib.seriesRepository.updateCustomVolume(volume.copy(title = "First"))
        lib.seriesRepository.moveToCustomVolume("b", S, volume.id, listOf("b9"))
        assertEquals(listOf("First" to listOf("b9")), lib.seriesRepository.customVolumes("a", S).first().map { it.title to it.itemIds })
        assertEquals(lib.seriesRepository.customVolumes("a", S).first(), lib.seriesRepository.customVolumes("b", S).first())
        lib.seriesRepository.replaceCustomVolumes("b", S, blockSize = null, overSource = false)
        assertEquals(emptyList(), db.customVolumes().listAll())
        assertEquals(emptyList(), db.seriesGrouping().listAll())
    }

    @Test fun aVolumeIsDeletedThroughAnySource() = runTest {
        works.join(a, b)
        val volume = lib.seriesRepository.addCustomVolume("a", S, "One")
        lib.seriesRepository.deleteCustomVolume("b", S, volume.id)
        assertEquals(emptyList(), db.customVolumes().listAll())
    }

    @Test fun theCoverIsTheWorks() = runTest {
        db.customCovers().upsert(CustomCover("b", S, png(1), 1))
        db.customCovers().upsert(CustomCover("a", S, png(2), 1))
        works.join(a, b)
        assertContentEquals(png(2), lib.artwork.customCover("b", S).first()?.read())
        lib.artwork.setCustomCover("b", S, png(3))
        assertContentEquals(png(3), lib.artwork.customCover("a", S).first()?.read())
        val covers = lib.artwork.customCovers().first()
        assertContentEquals(png(3), covers["a" to S]?.read())
        assertContentEquals(png(3), covers["b" to S]?.read())
        lib.artwork.resetCustomCover("b", S)
        assertEquals(emptySet(), lib.artwork.customCovers().first().keys, "the cover the source had of its own stays hidden")
        assertNull(lib.artwork.customCover("b", S).first())
    }

    @Test fun theFrameOfATorrentIsNoCoverOfItsWork() = runTest {
        db.torrents().add(TorrentRow("t", null, null, "T", null, 1, frame = png(1).toByteString().sha256().hex()))
        db.customCovers().upsert(CustomCover(TORRENT_SOURCE, "t", png(1), 1))
        val torrent = a.copy(key = WorkKey(TORRENT_SOURCE, "t"))
        works.join(b, torrent)
        assertNull(db.customCovers().image("b", S))
        works.removeSource(b.key, torrent.key)
        works.join(torrent, c)
        works.removeSource(torrent.key, torrent.key)
        assertNull(db.customCovers().image("c", S))
        assertContentEquals(png(1), db.customCovers().image(TORRENT_SOURCE, "t"), "it stays with the torrent")
    }

    @Test fun aTrackerIsLinkedToTheWork() = runTest {
        works.join(a, b)
        lib.tracking.link(row("b"), TrackerService.ANILIST, "7")
        assertEquals(mapOf(TrackerService.ANILIST to "7"), lib.tracking.links("a", S).first())
        assertEquals(mapOf(TrackerService.ANILIST to "7"), lib.tracking.links("b", S).first())
        assertEquals(listOf(LocalKeys.tracked("a", S)), db.externalIds().list().map { it.localKey })
        lib.tracking.unlink(row("b"), TrackerService.ANILIST)
        assertEquals(emptyMap(), lib.tracking.links("a", S).first())
    }

    private fun record(source: String, remote: String, service: String = "anilist") = TrackerRecord(source, S, service, remote, null, "T", "", 1, 0.0, 0.0, 0, null, null, 1)

    private fun pending(source: String, number: Double) = PendingProgress(source, S, "/$number", number, "Ch", finished = true, page = 0, addedAtMillis = 1)

    private suspend fun fill(source: String, remote: String) {
        db.seriesGrouping().upsert(SeriesGrouping(source, S, 20, true, 1))
        db.customVolumes().upsert(CustomVolume(source, S, "v-$source", "Vol $source", 0))
        db.customCovers().upsert(CustomCover(source, S, png(remote.toInt()), 1))
        db.customCovers().upsert(CustomCover(source, "$S#volume:v-$source", png(9), 1))
        db.trackerRecords().upsertAll(listOf(record(source, remote)))
        lib.tracking.setExternalId(LocalKeys.tracked(source, S), "anilist", remote)
    }

    @Test fun joiningFillsWhatTheHomeLacks() = runTest {
        fill("b", "2")
        works.join(a, b)
        assertEquals(listOf(20), db.seriesGrouping().among("a", listOf(S)).map { it.blockSize })
        assertEquals(listOf("Vol b"), db.customVolumes().list("a", S).map { it.title })
        assertContentEquals(png(2), db.customCovers().image("a", S))
        assertContentEquals(png(9), db.customCovers().image("a", "$S#volume:v-b"))
        assertEquals(listOf("2"), db.trackerRecords().forWork("a", S).map { it.remoteId })
        assertEquals("2", db.externalIds().get(LocalKeys.tracked("a", S), "anilist")?.id)
        assertEquals(1, db.customVolumes().list("b", S).size, "the joined source keeps its own")
    }

    @Test fun joiningLeavesWhatTheHomeHas() = runTest {
        fill("a", "1")
        fill("b", "2")
        db.trackerRecords().upsertAll(listOf(record("b", "3", "mal")))
        works.join(a, b)
        assertEquals(listOf("Vol a"), db.customVolumes().list("a", S).map { it.title })
        assertContentEquals(png(1), db.customCovers().image("a", S))
        assertEquals(setOf("anilist" to "1", "mal" to "3"), db.trackerRecords().forWork("a", S).map { it.service to it.remoteId }.toSet())
        assertEquals("1", db.externalIds().get(LocalKeys.tracked("a", S), "anilist")?.id)
    }

    @Test fun aRecordOfAnotherIdThanTheHomesLinkIsLeftOut() = runTest {
        lib.tracking.setExternalId(LocalKeys.tracked("a", S), "anilist", "1")
        db.trackerRecords().upsertAll(listOf(record("b", "2")))
        works.join(a, b)
        assertEquals(emptyList(), db.trackerRecords().forWork("a", S))
    }

    @Test fun aHomeWithABlockSizeKeepsItOverTheOthersVolumes() = runTest {
        db.seriesGrouping().upsert(SeriesGrouping("a", S, 10, true, 1))
        fill("b", "2")
        works.join(a, b)
        assertEquals(emptyList(), db.customVolumes().list("a", S), "own volumes would win over the block size")
        assertEquals(listOf(10), db.seriesGrouping().among("a", listOf(S)).map { it.blockSize })
    }

    @Test fun theCoversOfOwnVolumesGoWithTheVolumes() = runTest {
        fill("a", "1")
        works.join(a, source("other").copy(key = WorkKey("c", "t")))
        works.removeSource(a.key, a.key)
        assertEquals(listOf("v-a"), db.customVolumes().list("c", "t").map { it.id })
        assertContentEquals(png(9), db.customCovers().image("c", "t#volume:v-a"))
        assertNull(db.customCovers().image("a", "$S#volume:v-a"))
    }

    @Test fun aSourceMovedToAnotherWorkLeavesItsMarksInTheOldOne() = runTest {
        read(chapter("a", 1), chapter("b", 2))
        works.join(a, b)
        assertTrue(works.addSource(c, b))
        assertEquals(listOf<Double?>(2.0), db.pendingProgress().forWork("a", S).map { it.number })
        assertEquals(1, db.tracked().get("c", S)?.progress)
    }

    @Test fun theCachedSeriesOfASourceOfASavedWorkStays() = runTest {
        db.tracked().upsert(row("a"))
        works.join(a, b)
        lib.sourceCalls.write(CacheEntry.series("b", S), Series(S, "B", ""))
        lib.sourceCalls.write(CacheEntry.series("c", S), Series(S, "C", ""))
        db.channelCache().deleteFetchedBefore(Long.MAX_VALUE)
        assertEquals("B", lib.sourceCalls.read(CacheEntry.series("b", S))?.value?.title)
        assertNull(lib.sourceCalls.read(CacheEntry.series("c", S)))
    }
}
