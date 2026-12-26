package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class AddedTorrentsTest {
    private val link = assertNotNull(torrentLink("magnet:?xt=urn:btih:${"a".repeat(40)}&dn=Harbor.Lights.S01.1080p"))
    private val file = "a torrent".encodeUtf8()
    private val engine = FakeTorrentEngine(
        listOf(
            FakeTorrentContent(link.id, setOf(link.source, TorrentSource.File(file)), mapOf("H/H.S01E02.mkv" to ByteArray(20), "H/H.S01E01.mkv" to ByteArray(10))),
        ),
    )
    private val graph = testGraph(torrentEngine = engine)

    private fun added(patience: Duration = 1.minutes) = AddedTorrents(graph.db, graph.get(), { 5L }, graph.scope, graph.get(DefaultDispatcher), patience)

    private fun test(on: Boolean = true, block: suspend CoroutineScope.() -> Unit): Unit = runBlocking {
        graph.prefs.set(TorrentsOnPref, on)
        withTimeout(30.seconds) { block() }
    }

    @Test fun addingALinkConnectsToNobody() = test {
        val added = added()
        assertEquals(link.id, added.add(link))
        assertEquals(link.id, added.add(link))
        val shown = added.all.first().single()
        assertEquals(1, added.count.first())
        assertEquals("Harbor Lights", shown.title)
        assertNull(shown.content)
        assertEquals(TorrentSearch.IDLE, shown.search)
        assertEquals(0, engine.starts)
    }

    @Test fun searchingFindsTheFilesAndLetsGoOfTheTorrent() = test {
        val added = added()
        added.add(link)
        added.search(link.id)
        val shown = added.torrent(link.id).first { it?.content != null && it.search == TorrentSearch.IDLE }
        assertEquals(listOf(1, 2), shown?.content?.entries?.map { it.number })
        assertEquals(30, shown?.size)
        assertFalse(engine.isRunning)
        added.search(link.id)
        assertEquals(1, engine.starts)
    }

    @Test fun nobodySharingEndsTheSearchAndItCanBeTriedAgain() = test {
        val silent = object : TorrentEngine by engine {
            var answers = false
            override suspend fun open(source: TorrentSource): Torrent {
                val real = engine.open(source)
                return object : Torrent by real {
                    override suspend fun files() = if (answers) real.files() else kotlinx.coroutines.awaitCancellation()
                }
            }
        }
        val graph = testGraph(torrentEngine = silent)
        graph.prefs.set(TorrentsOnPref, true)
        val added = AddedTorrents(graph.db, graph.get(), { 5L }, graph.scope, graph.get(DefaultDispatcher), 50.milliseconds)
        added.add(link)
        added.torrent(link.id).test {
            assertEquals(TorrentSearch.IDLE, awaitItem()?.search)
            added.search(link.id)
            assertEquals(TorrentSearch.LOOKING, awaitItem()?.search)
            assertEquals(TorrentSearch.NOBODY, awaitItem()?.search)
            silent.answers = true
            // why: the answer comes at once, so the state in between may never be seen
            added.search(link.id)
            cancelAndIgnoreRemainingEvents()
        }
        assertNotNull(added.torrent(link.id).first { it?.content != null })
    }

    @Test fun anEngineThatFailsSaysSo() = test {
        val added = added()
        added.add(link)
        engine.failure = IOException("secret name")
        added.search(link.id)
        added.torrent(link.id).first { it?.search == TorrentSearch.FAILED }
    }

    @Test fun aTorrentFileShowsItsFilesWithNoConnection() = test {
        val added = added()
        val id = added.add(file)
        assertEquals(2, added.torrent(id).first()?.content?.entries?.size)
        assertEquals(TorrentSource.File(file), added.source(id))
        assertEquals(0, engine.starts)
    }

    @Test fun aFileCompletesALinkThatFoundNobody() = test {
        val added = added()
        added.add(link)
        added.add(file)
        assertNotNull(added.all.first().single().content)
        assertEquals(link.source, added.source(link.id))
    }

    @Test fun whatIsNotATorrentIsNotAdded() = test {
        val added = added()
        assertFailsWith<IOException> { added.add("nothing".encodeUtf8()) }
        assertFailsWith<IOException> { added.add(ByteString.of(*ByteArray(MAX_TORRENT_FILE_BYTES + 1))) }
        assertEquals(emptyList(), added.all.first())
    }

    @Test fun offMeansNoSearchAndNoFile() = test(on = false) {
        val added = added()
        added.add(link)
        added.search(link.id)
        added.torrent(link.id).first { it?.search == TorrentSearch.IDLE }
        assertFailsWith<TorrentsOffException> { added.add(file) }
        assertEquals(0, engine.starts)
    }

    @Test fun turningTorrentsOffEndsASearchThatWaitsForTheNetwork() = test {
        // Only with a proxy or the tunnel, and there is neither
        graph.prefs.set(TorrentsRoutedOnlyPref, true)
        val added = added()
        added.add(link)
        added.search(link.id)
        added.torrent(link.id).first { it?.search == TorrentSearch.LOOKING }
        graph.prefs.set(TorrentsOnPref, false)
        added.torrent(link.id).first { it?.search != TorrentSearch.LOOKING }
        graph.prefs.set(TorrentsRoutedOnlyPref, false)
        graph.prefs.set(TorrentsOnPref, true)
        added.search(link.id)
        assertNotNull(added.torrent(link.id).first { it?.content != null })
    }

    @Test fun ofAVeryLongListOnlyWhatPlaysIsSureToBeKept() = test {
        val many = "many".encodeUtf8()
        val files = (1..10_050).associate { "x/$it.jpg" to ByteArray(0) } + ("x/film.mkv" to ByteArray(1))
        val graph = testGraph(torrentEngine = FakeTorrentEngine(listOf(FakeTorrentContent(link.id, setOf(TorrentSource.File(many)), files))))
        graph.prefs.set(TorrentsOnPref, true)
        val added = AddedTorrents(graph.db, graph.get(), { 5L }, graph.scope, graph.get(DefaultDispatcher))
        added.add(many)
        val content = assertNotNull(added.torrent(link.id).first()?.content)
        assertEquals("x/film.mkv", content.entries.single().file.path)
        assertEquals(9_999, content.others.size)
    }

    @Test fun removingForgetsIt() = test {
        val added = added()
        added.add(link)
        added.remove(link.id)
        assertEquals(emptyList(), added.all.first())
        assertNull(added.source(link.id))
    }
}
