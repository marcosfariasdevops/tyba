package io.gitlab.marcosfariasdev.tyba.sharedlogic.stream

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeProgressServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PartRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.RoomStreamRepository
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val REPO = "https://repo.test/index.json"

private const val BOTH = """
globalThis.extension = {
  async progress(id) { const r = await http.get("https://example.org/progress/" + id); return r.body === "" ? null : JSON.parse(r.body); },
  async setProgress(id, partId, s, f) { await http.get("https://example.org/set/" + id + "/" + partId + "/" + s + "/" + f); },
};
"""

class AudiobookSyncTest {
    private val parts = listOf(Part("c1", "One", 600), Part("c2", "Two", 1_200), Part("c3", "Three", 300))
    private val server = FakeProgressServer()
    private val lib = testGraph(extensionHttp = server.http)
    private val m = manifest()
    private val book = PlayItem(m.id, "b", ContentType.AUDIOBOOK, "Book", "https://example.org/b")

    private fun install(code: String = BOTH, capabilities: Set<Capability> = setOf(Capability.SEARCH, Capability.PROGRESS)) = runBlocking {
        val keys = Keys()
        val mb = lenientJson.encodeToString(m.copy(capabilities = capabilities))
        lib.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        lib.db.extensions().upsertInstalled(InstalledExtension(m.id, REPO, "Test", "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray())))
    }

    private val roomStreams get() = lib.streams as RoomStreamRepository

    private suspend fun pull() = lib.sourceCalls.callSource(book.source) { roomStreams.pullProgress(it, book, parts) }

    private suspend fun resumesAt(): Pair<String?, Long> {
        val id = lib.history.resumePart(book, parts.map { it.id })
        return id to (id?.let { lib.history.resumePartPosition(book, it) } ?: 0)
    }

    @Test fun thePushReachesTheSourceWithTheItemChapterPositionAndFinished() = runBlocking {
        install()
        lib.history.pushProgress(book, "c2", 90_500, finished = false)
        lib.history.markPartHeard(book, parts[2], heard = true)
        assertEquals(listOf("set/b/c2/90.5/false", "set/b/c3/300/true"), server.calls)
    }

    @Test fun aSourceWithoutTheCapabilityIsNeverCalled() = runBlocking {
        install(capabilities = setOf(Capability.SEARCH))
        lib.history.pushProgress(book, "c2", 90_500, finished = false)
        lib.history.markPartHeard(book, parts[0], heard = true)
        pull()
        assertEquals(emptyList(), server.calls)
    }

    @Test fun aSourceThatExportsOnlyOneOfTheCallsIsNeverCalled() = runBlocking {
        install(code = """globalThis.extension = { async setProgress(id) { await http.get("https://example.org/set/" + id); } };""")
        lib.history.pushProgress(book, "c2", 90_500, finished = false)
        pull()
        assertEquals(emptyList(), server.calls)
    }

    @Test fun aSourceClockBehindStillWinsOnceItsPlaceChanges() = runBlocking {
        install()
        lib.history.recordPartProgress(book, PartRef("c1", 1, 3, "parts"), 100_000, 600_000)
        server.clock = 10
        server.write("c2", 60.0)
        pull()
        assertEquals("c1" to 100_000L, resumesAt())
        server.clock = 20
        server.write("c3", 30.0, listOf("c1", "c2"))
        pull()
        assertEquals("c3" to 30_000L, resumesAt())
    }

    @Test fun aSourceClockAheadDoesNotWinAgainWithoutAChange() = runBlocking {
        install()
        server.clock = 9_000_000_000_000
        server.write("c2", 60.0)
        pull()
        assertEquals("c2" to 60_000L, resumesAt())
        lib.history.recordPartProgress(book, PartRef("c3", 3, 3, "parts"), 40_000, 300_000)
        pull()
        assertEquals("c3" to 40_000L, resumesAt())
    }

    @Test fun theEchoOfTheLastPushDoesNotMoveTheListenerBack() = runBlocking {
        install()
        server.clock = 5
        lib.history.pushProgress(book, "c2", 100_000, finished = false)
        lib.history.recordPartProgress(book, PartRef("c2", 2, 3, "parts"), 200_000, 1_200_000)
        pull()
        assertEquals("c2" to 200_000L, resumesAt())
        assertTrue(server.calls.last().startsWith("progress/"))
    }
}
