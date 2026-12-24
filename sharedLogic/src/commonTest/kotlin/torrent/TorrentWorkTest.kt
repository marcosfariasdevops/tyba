package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.encodeUtf8
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

/** docs/torrents.md: a torrent is a work of the library, whose entries are its files. */
class TorrentWorkTest {
    private val id = "a".repeat(40)

    private fun with(vararg files: String, block: suspend (TestGraph) -> Unit) = runBlocking {
        val file = "a torrent".encodeUtf8()
        val graph = testGraph(torrentEngine = FakeTorrentEngine(listOf(FakeTorrentContent(id, setOf(TorrentSource.File(file)), files.associateWith { ByteArray(10) }))))
        graph.prefs.set(TorrentsOnPref, true)
        assertEquals(id, graph.get<AddedTorrents>().add(file))
        block(graph)
    }

    @Test fun theSeasonsAreItsSectionsAndTheFilesTheirEntries() = with("Harbor Lights/Harbor.Lights.S02E01.mkv", "Harbor Lights/Harbor.Lights.S01E02.mkv", "Harbor Lights/Harbor.Lights.S01E01.mkv") { graph ->
        val info = graph.seriesRepository.info(TORRENT_SOURCE, id)
        assertFalse(info.followed)
        assertEquals(ContentType.VIDEO, info.series.type)
        assertEquals(listOf(1, 2), info.series.sections.map { it.number })
        val first = graph.seriesRepository.sectionEntries(TORRENT_SOURCE, id, info.series.sections.first().id, null).items
        assertEquals(listOf(1.0, 2.0), first.map { it.entry?.number })
        assertEquals("$id/Harbor Lights/Harbor.Lights.S01E01.mkv", first.first().id)
        assertEquals(setOf(id), first.map { it.entry?.seriesId }.toSet())
        assertFalse(first.first().toPlayItem(TORRENT_SOURCE).downloadable)
    }

    @Test fun musicIsAWorkOfTracks() = with("Night Buses Live/01 Depot.flac", "Night Buses Live/02 Last Stop.flac", "Night Buses Live/cover.jpg") { graph ->
        val series = graph.seriesRepository.info(TORRENT_SOURCE, id).series
        assertEquals(ContentType.MUSIC, series.type)
        assertEquals(2, graph.seriesRepository.sectionEntries(TORRENT_SOURCE, id, series.sections.single().id, null).items.size)
    }

    @Test fun aLinkWhoseFilesAreNotKnownHasNoSections() = runBlocking {
        val graph = testGraph()
        graph.get<AddedTorrents>().add(assertNotNull(torrentLink("magnet:?xt=urn:btih:$id&dn=Harbor.Lights.1080p")))
        val series = graph.seriesRepository.info(TORRENT_SOURCE, id).series
        assertEquals("Harbor Lights", series.title)
        assertEquals(emptyList(), series.sections)
    }

    @Test fun nothingNewCanComeSoItIsNotFollowed() = with("a.mkv") { graph ->
        val series = graph.seriesRepository.info(TORRENT_SOURCE, id).series
        assertFailsWith<IllegalArgumentException> { graph.seriesRepository.followSeries(TORRENT_SOURCE, series, emptySet(), emptyList()) }
    }
}
