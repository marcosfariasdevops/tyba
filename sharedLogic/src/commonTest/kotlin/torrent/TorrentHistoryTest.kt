package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.Retention
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeriesKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.seriesSpeedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchProbe
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.ByteString.Companion.encodeUtf8
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** docs/torrents.md: what was watched of a torrent, on this device and on a paired one. */
class TorrentHistoryTest {
    private val id = "a".repeat(40)
    private val file = "a torrent".encodeUtf8()
    private val found = "magnet:?xt=urn:btih:$id"
    private val paths = listOf("H/H.S01E01.mkv", "H/H.S01E02.mkv", "H/H.S02E01.mkv")

    // A later mark is later in the history
    private var now = 1_000_000L

    private fun engine() = FakeTorrentEngine(listOf(FakeTorrentContent(id, setOf(TorrentSource.File(file), TorrentSource.Link(found)), paths.associateWith { ByteArray(10) })))

    private suspend fun device(engine: FakeTorrentEngine = engine(), db: TybaDatabase = testDatabase(), on: Boolean = true) = testGraph(torrentEngine = engine, db = db, clock = { ++now }).also { it.prefs.set(TorrentsOnPref, on) }

    private suspend fun TestGraph.episodes(): List<PlayItem> {
        val sections = seriesRepository.info(TORRENT_SOURCE, id).series.sections
        return sections.flatMap { seriesRepository.sectionEntries(TORRENT_SOURCE, id, it.id, null).items }.map { it.toPlayItem(TORRENT_SOURCE) }
    }

    /** What [from] logged reaches [to], as when they are paired. */
    private suspend fun sync(from: TestGraph, to: TestGraph) {
        SyncStore(to.db).run {
            start("to")
            apply(SyncStore(from.db).after(0, "to", limit = 1_000))
        }
    }

    private fun test(block: suspend () -> Unit): Unit = runBlocking { withTimeout(30.seconds) { block() } }

    @Test fun itResumesAfterARestart() = test {
        val db = testDatabase()
        val before = device(db = db)
        before.get<AddedTorrents>().add(file)
        val episode = before.episodes().first()
        before.history.recordProgress(episode, 600_000, 2_400_000, live = false)
        val after = device(db = db)
        val next = assertNotNull(after.seriesRepository.seriesContinue(TORRENT_SOURCE, id).first())
        assertEquals(episode.itemId, next.item.itemId)
        assertEquals(600_000, after.history.resumePosition(next.item))
        after.get<StreamRepository>().resolveMedia(next.item).arriving?.close()
    }

    @Test fun theNextFileOfAPackFollowsIntoTheNextSeason() = test {
        val here = device()
        here.get<AddedTorrents>().add(file)
        val episodes = here.episodes()
        for ((watched, next) in episodes.zipWithNext()) {
            here.history.markWatched(watched)
            assertEquals(next.itemId, here.seriesRepository.entryToContinue(TORRENT_SOURCE, id)?.itemId)
        }
        here.history.markWatched(episodes.last())
        assertNull(here.seriesRepository.entryToContinue(TORRENT_SOURCE, id))
    }

    @Test fun aPairedDeviceWithTorrentsOffKeepsTheLinkAndFetchesNothing() = test {
        val first = device()
        SyncStore(first.db).start("from")
        first.get<AddedTorrents>().add(file)
        first.history.recordProgress(first.episodes().first(), 600_000, 2_400_000, live = false)
        val engine = engine()
        val second = device(engine, on = false)
        sync(first, second)
        val row = second.db.history().list().single()
        assertEquals(found, row.url)
        assertEquals(found, second.get<AddedTorrents>().kept(id).first()?.magnet)
        assertFailsWith<TorrentsOffException> { second.get<StreamRepository>().resolveMedia(row.toPlayItem()) }
        assertEquals(emptyList(), second.get<AddedTorrents>().all.first())
        assertEquals(0, engine.starts)
        // Turned on there, playing it is what adds it
        second.prefs.set(TorrentsOnPref, true)
        assertNotNull(second.get<StreamRepository>().resolveMedia(row.toPlayItem()).arriving).close()
        assertEquals(id, second.get<AddedTorrents>().all.first().single().id)
        assertEquals(600_000, second.history.resumePosition(row.toPlayItem()))
    }

    @Test fun clearingTheHistoryClearsTheLink() = test {
        val here = device()
        here.get<AddedTorrents>().add(file)
        here.history.recordProgress(here.episodes().first(), 600_000, 2_400_000, live = false)
        here.get<AddedTorrents>().remove(id)
        assertNotNull(here.get<AddedTorrents>().kept(id).first())
        here.history.clear()
        assertNull(here.get<AddedTorrents>().kept(id).first())
    }

    @Test fun clearingTheHistoryClearsWhatWasPickedForATorrent() = test {
        val here = device()
        val torrent = seriesSpeedPref(SeriesKey(TORRENT_SOURCE, id))
        val other = seriesSpeedPref(SeriesKey("yt", "a series"))
        listOf<suspend () -> Unit>({ here.history.clear() }, { here.history.clear(TORRENT_SOURCE) }).forEach { clear ->
            here.prefs.set(torrent, 2f)
            here.prefs.set(other, 2f)
            here.history.clear("yt")
            assertEquals(2f, here.prefs.prefValue(torrent))
            clear()
            assertNull(here.prefs.prefValue(torrent))
            assertEquals(2f, here.prefs.prefValue(other))
        }
    }

    @Test fun whatWasPickedGoesWithTheLastEntryOfATorrent() = test {
        val here = device()
        here.get<AddedTorrents>().add(file)
        val (first, second) = here.episodes()
        val torrent = seriesSpeedPref(SeriesKey(TORRENT_SOURCE, id))
        val other = seriesSpeedPref(SeriesKey(TORRENT_SOURCE, "b".repeat(40)))
        listOf<suspend (PlayItem) -> Unit>(
            { here.history.remove(it.source, it.itemId) },
            { here.history.markUnwatched(it.source, it.itemId) },
            { episode ->
                val row = assertNotNull(here.db.history().get(episode.source, episode.itemId))
                here.db.history().upsert(row.copy(lastWatchedAtMillis = 0))
                here.prefs.set(HistoryKeepPref, Retention.entries.first { it.days == 30 })
                here.history.prune(31 * 24 * 60 * 60 * 1000L)
            },
        ).forEach { forget ->
            here.prefs.set(torrent, 2f)
            // Picked before anything of it was logged
            here.prefs.set(other, 2f)
            listOf(first, second).forEach { here.history.recordProgress(it, 600_000, 2_400_000, live = false) }
            listOf(first, second).forEach { here.db.history().upsert(assertNotNull(here.db.history().get(it.source, it.itemId)).copy(lastWatchedAtMillis = 30 * 24 * 60 * 60 * 1000L)) }
            forget(first)
            assertEquals(2f, here.prefs.prefValue(torrent))
            forget(second)
            assertNull(here.prefs.prefValue(torrent))
            assertEquals(2f, here.prefs.prefValue(other))
        }
    }

    @Test fun musicThatOnlyTheHistoryKnowsStaysMusic() = test {
        val here = device()
        here.history.recordProgress(PlayItem(TORRENT_SOURCE, "$id/A/01.flac", ContentType.MUSIC, "01", found, entry = EntryRef(id, "A", "files", null, 1.0)), 60_000, 240_000, live = false)
        val series = here.seriesRepository.info(TORRENT_SOURCE, id).series
        assertEquals("A" to ContentType.MUSIC, series.title to series.type)
    }

    @Test fun aLinkThatNamesAnotherTorrentBringsNothing() = test {
        val here = device()
        val item = PlayItem(TORRENT_SOURCE, "${"b".repeat(40)}/${paths.first()}", ContentType.VIDEO, "x", found)
        assertFailsWith<IOException> { here.get<StreamRepository>().resolveMedia(item) }
        assertEquals(emptyList(), here.get<AddedTorrents>().all.first())
    }

    @Test fun otherPeopleNeverGetTheLink() = test {
        val here = device()
        here.get<AddedTorrents>().add(file)
        val episode = here.episodes().first()
        assertTrue(episode.url.isNotEmpty())
        assertEquals("", episode.toWire().url)
        assertEquals("https://h.example", episode.copy(source = "yt", url = "https://h.example").toWire().url)
    }

    @Test fun aLinkFromAnotherPersonIsDroppedAndTheirSuggestionOpensNothing() = test {
        val engine = engine()
        val here = device(engine)
        val episode = here.run {
            get<AddedTorrents>().add(file)
            episodes().first().also { get<AddedTorrents>().remove(id) }
        }
        val sent = episode.toWire().copy(url = found)
        assertEquals("", sent.toPlayItem().url)
        assertEquals(LoadFailure.NOT_FOUND, here.get<WatchProbe>().probe(sent))
        assertEquals(emptyList(), here.get<AddedTorrents>().all.first())
        // One that is here can play, and saying so starts nothing
        here.get<AddedTorrents>().add(file)
        assertNull(here.get<WatchProbe>().probe(sent))
        assertEquals(0, engine.starts)
    }

    @Test fun watchingTogetherUsesAndKeepsTheLinkOfThisDevice() = test {
        val here = device()
        here.get<AddedTorrents>().add(file)
        val (first, second) = here.episodes()
        val streams = here.get<StreamRepository>()
        assertEquals(found, streams.located(first.toWire().toPlayItem()).url)
        here.history.recordProgress(first, 600_000, 2_400_000, live = false)
        // Opened when this device had no link of it
        here.history.recordProgress(second.copy(url = ""), 600_000, 2_400_000, live = false)
        here.get<AddedTorrents>().remove(id)
        assertEquals(found, here.get<AddedTorrents>().kept(id).first()?.magnet)
        assertEquals(found, streams.located(second.toWire().toPlayItem()).url)
        here.history.clear()
        assertEquals("", streams.located(second.toWire().toPlayItem()).url)
    }

    @Test fun aWorkThatOnlyTheHistoryKnowsIsSavedWithItsNameAndLink() = test {
        val here = device()
        here.get<AddedTorrents>().add(file)
        val episode = here.episodes().first()
        here.history.recordProgress(episode, 600_000, 2_400_000, live = false)
        here.get<AddedTorrents>().remove(id)
        val work = here.seriesRepository.info(TORRENT_SOURCE, id).series
        assertEquals(checkNotNull(episode.entry).seriesTitle, work.title)
        assertTrue(work.title.isNotEmpty())
        assertEquals(found, work.url)
    }
}
