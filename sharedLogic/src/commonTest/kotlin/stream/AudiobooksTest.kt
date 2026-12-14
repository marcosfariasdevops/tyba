package io.gitlab.marcosfariasdev.tyba.sharedlogic.stream

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ListeningProgress
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MemoryStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.VerifiedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PartRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.bookPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.RoomStreamRepository
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudiobooksTest {
    private val parts = listOf(Part("c1", "One", 600), Part("c2", "Two", 1_200), Part("c3", "Three", 300))
    private fun book(source: String = "rss") = PlayItem(source, "b", ContentType.AUDIOBOOK, "Book", "http://b", "a", "Author")

    @Test fun theBooksPlaceCountsTheChaptersBefore() {
        val place = bookPlace(parts, 1, 300_000)
        assertEquals(BookPlace(900_000, 2_100_000), place)
        assertEquals(1_200_000, place?.remainingMillis)
        assertEquals(900_000f / 2_100_000, place?.fraction)
    }

    @Test fun aPositionPastItsChapterStaysInIt() {
        assertEquals(2_100_000, bookPlace(parts, 2, 999_999_999)?.elapsedMillis)
        assertEquals(0, bookPlace(parts, 0, -5)?.elapsedMillis)
    }

    @Test fun aChapterWithoutALengthLeavesTheBookUnmeasured() {
        assertNull(bookPlace(parts + Part("c4", "Four"), 0, 0))
        assertNull(bookPlace(parts, 3, 0))
        assertNull(bookPlace(emptyList(), 0, 0))
    }

    @Test fun aChapterIsMarkedHeardAndNotHeard() = runTest {
        val lib = testGraph()
        lib.history.markPartHeard(book(), parts[1], heard = true)
        assertEquals(PartProgress("rss", "b", "c2", 1_200_000, 1_200_000, true, 1_000_000), lib.db.partProgress().get("rss", "b", "c2"))
        lib.history.markPartHeard(book(), parts[1], heard = false)
        val row = lib.db.partProgress().get("rss", "b", "c2")
        assertFalse(row!!.finished)
        assertEquals(0, row.positionMillis)
    }

    @Test fun aHeardChapterIsSkippedOnResume() = runTest {
        val lib = testGraph()
        lib.history.recordPartProgress(book(), PartRef("c1", 1, 3, "parts"), 100_000, 600_000)
        lib.history.markPartHeard(book(), parts[0], heard = true)
        assertEquals("c2", lib.history.resumePart(book(), parts.map { it.id }))
    }

    @Test fun aNewerRemotePlaceIsAdopted() = runTest {
        val lib = testGraph(now = 5_000)
        lib.history.recordPartProgress(book(), PartRef("c1", 1, 3, "parts"), 100_000, 600_000)
        assertTrue(lib.history.adoptProgress(book(), parts, ListeningProgress("c2", 90.0, 6_000, listOf("c1"))))
        assertEquals("c2", lib.history.resumePart(book(), parts.map { it.id }))
        assertEquals(90_000, lib.history.resumePartPosition(book(), "c2"))
        assertTrue(lib.db.partProgress().get("rss", "b", "c1")!!.finished)
    }

    @Test fun anOlderRemotePlaceIsIgnored() = runTest {
        val lib = testGraph(now = 5_000)
        lib.history.recordPartProgress(book(), PartRef("c1", 1, 3, "parts"), 100_000, 600_000)
        assertFalse(lib.history.adoptProgress(book(), parts, ListeningProgress("c3", 90.0, 5_000, listOf("c1", "c2"))))
        assertEquals("c1", lib.history.resumePart(book(), parts.map { it.id }))
        assertNull(lib.db.partProgress().get("rss", "b", "c2"))
    }

    @Test fun aRemoteChapterTheBookNoLongerHasOnlyMarksTheHeardOnes() = runTest {
        val lib = testGraph()
        assertTrue(lib.history.adoptProgress(book(), parts, ListeningProgress("gone", 10.0, 2_000_000, listOf("c1"))))
        assertNull(lib.db.history().get("rss", "b"))
        assertTrue(lib.db.partProgress().get("rss", "b", "c1")!!.finished)
    }

    // why: the pull is internal to the Room repository, so the cast lives here once
    private suspend fun TestGraph.pullProgress(rt: ExtensionRuntime, item: PlayItem, parts: List<Part>) = (streams as RoomStreamRepository).pullProgress(rt, item, parts)

    private suspend fun source(code: String) = ExtensionRuntime.load(VerifiedExtension(manifest().copy(capabilities = setOf(Capability.SEARCH, Capability.PROGRESS)), code), { error("no http") }, MemoryStore())

    @Test fun thePullAdoptsTheSourcesPlace() = runTest {
        val lib = testGraph()
        source("""globalThis.extension = { progress: () => ({ partId: "c3", positionSeconds: 30, updatedAtMillis: 2000000 }), setProgress: () => {} };""").use {
            lib.pullProgress(it, book("ext"), parts)
        }
        assertEquals("c3", lib.history.resumePart(book("ext"), parts.map { it.id }))
    }

    @Test fun aFailingPullLeavesTheLocalPlace() = runTest {
        val lib = testGraph()
        lib.history.recordPartProgress(book("ext"), PartRef("c1", 1, 3, "parts"), 100_000, 600_000)
        source("""globalThis.extension = { progress: () => { throw new Error("server down"); }, setProgress: () => {} };""").use {
            lib.pullProgress(it, book("ext"), parts)
        }
        assertEquals("c1", lib.history.resumePart(book("ext"), parts.map { it.id }))
    }

    @Test fun onlyAudiobooksPull() = runTest {
        val lib = testGraph()
        source("""globalThis.extension = { progress: () => ({ partId: "c3", positionSeconds: 30, updatedAtMillis: 2000000 }), setProgress: () => {} };""").use {
            lib.pullProgress(it, book("ext").copy(type = ContentType.PODCAST), parts)
        }
        assertNull(lib.db.history().get("ext", "b"))
    }
}
