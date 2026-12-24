package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class WatchProbeTest {
    private fun item(type: ContentType, source: String = "source", id: String = "item") = PlayItem(source, id, type, "Title", "https://example.org/item")

    @Test
    fun eachQueueableTypeUsesItsOwnLoaderAndUnsupportedTypesReturnOther() = runTest {
        val calls = mutableListOf<String>()
        val resolve: suspend (PlayItem) -> Unit = { calls += "media:${it.type}:${it.itemId}" }
        val comic: suspend (String, String) -> Unit = { source, id -> calls += "comic:$source:$id" }
        val book: suspend (String, String) -> Unit = { source, id -> calls += "book:$source:$id" }
        val localBook: suspend (io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow) -> Unit = { calls += "local:${it.itemId}" }
        suspend fun probe(item: PlayItem) = probeWatchItem(item, resolve, comic, book, localBook)

        assertNull(probe(item(ContentType.VIDEO)))
        assertNull(probe(item(ContentType.MUSIC)))
        assertNull(probe(item(ContentType.LIVE)))
        assertNull(probe(item(ContentType.COMIC, "s", "comic-1")))
        assertNull(probe(item(ContentType.BOOK, "s", "book-1")))
        assertNull(probe(item(ContentType.BOOK, LOCAL_SOURCE, "hash")))
        assertEquals(LoadFailure.OTHER, probe(item(ContentType.PODCAST)))
        assertEquals(LoadFailure.OTHER, probe(item(ContentType.AUDIOBOOK)))
        assertEquals(
            listOf("media:VIDEO:item", "media:MUSIC:item", "media:LIVE:item", "comic:s:comic-1", "book:s:book-1", "local:hash"),
            calls,
        )
    }

    @Test
    fun probeFailuresMapToTheParticipantFailureReasons() = runTest {
        suspend fun failureFor(error: Throwable): LoadFailure? = probeWatchItem(
            item = item(ContentType.VIDEO),
            resolveMedia = { throw error },
            chapterPages = { _, _ -> },
            bookContent = { _, _ -> },
            openLocalBook = {},
        )

        assertEquals(LoadFailure.EXTENSION_MISSING, failureFor(Exception("extension not installed: source")))
        assertEquals(LoadFailure.EXTENSION_MISSING, failureFor(Exception("outer", IllegalStateException("missing extension"))))
        assertEquals(LoadFailure.NOT_FOUND, failureFor(Exception("HTTP 404")))
        assertEquals(LoadFailure.NOT_FOUND, failureFor(Exception("no such file in app storage")))
        assertEquals(LoadFailure.REGION_BLOCKED, failureFor(Exception("This video is not available in your country")))
        assertEquals(LoadFailure.OTHER, failureFor(Exception("boom")))
        assertEquals(LoadFailure.OTHER, failureOf(Exception("unclassified")))
        assertFailsWith<CancellationException> { failureFor(CancellationException("stop")) }
    }

    @Test
    fun theRepositoryProbeReportsAMissingExtensionFromTheRealGraph() = runTest {
        val graph = testGraph()
        val probe = RepositoryWatchProbe(graph.streams, graph.seriesRepository, graph.localBooks, graph.get())
        assertEquals(LoadFailure.EXTENSION_MISSING, probe.probe(item(ContentType.VIDEO, source = "missing-source")))
    }
}
