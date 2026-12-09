package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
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

/** A source server that keeps one book's place, stamped with its own [clock], which need not agree with the device's. */
private class FakeServer {
    var clock = 0L
    var place = ""
    val calls = mutableListOf<String>()

    fun write(partId: String, seconds: Double, finished: List<String> = emptyList()) {
        val ids = finished.joinToString(",") { "\"$it\"" }
        place = "{\"partId\":\"$partId\",\"positionSeconds\":$seconds,\"updatedAtMillis\":$clock,\"finishedPartIds\":[$ids]}"
    }

    val http = HttpFetcher { req ->
        val path = req.url.removePrefix("https://example.org/")
        synchronized(calls) { calls += path }
        if (path.startsWith("set/")) {
            val (_, _, part, seconds, finished) = path.split("/")
            write(part, seconds.toDouble(), if (finished == "true") listOf(part) else emptyList())
            HttpResponse(req.url, 200, emptyMap(), "")
        } else {
            HttpResponse(req.url, 200, emptyMap(), place)
        }
    }
}

class AudiobookSyncTest {
    private val parts = listOf(Part("c1", "One", 600), Part("c2", "Two", 1_200), Part("c3", "Three", 300))
    private val server = FakeServer()
    private val lib = testLibrary(extensionHttp = server.http)
    private val m = manifest(minApi = "1.35.0")
    private val book = PlayItem(m.id, "b", ContentType.AUDIOBOOK, "Book", "https://example.org/b")

    private fun install(code: String = BOTH, capabilities: Set<Capability> = setOf(Capability.SEARCH, Capability.PROGRESS)) = runBlocking {
        val keys = Keys()
        val mb = lenientJson.encodeToString(m.copy(capabilities = capabilities))
        lib.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        lib.db.extensions().upsertInstalled(InstalledExtension(m.id, REPO, "Test", "1.0.0", mb, code, keys.sign(mb.encodeToByteArray(), code.encodeToByteArray())))
    }

    private suspend fun pull() = lib.callSource(book.source) { lib.pullProgress(it, book, parts) }

    private suspend fun resumesAt(): Pair<String?, Long> {
        val id = lib.resumePart(book, parts.map { it.id })
        return id to (id?.let { lib.resumePartPosition(book, it) } ?: 0)
    }

    @Test fun thePushReachesTheSourceWithTheItemChapterPositionAndFinished() = runBlocking {
        install()
        lib.pushProgress(book, "c2", 90_500, finished = false)
        lib.markPartHeard(book, parts[2], heard = true)
        assertEquals(listOf("set/b/c2/90.5/false", "set/b/c3/300/true"), server.calls)
    }

    @Test fun aSourceWithoutTheCapabilityIsNeverCalled() = runBlocking {
        install(capabilities = setOf(Capability.SEARCH))
        lib.pushProgress(book, "c2", 90_500, finished = false)
        lib.markPartHeard(book, parts[0], heard = true)
        pull()
        assertEquals(emptyList(), server.calls)
    }

    @Test fun aSourceThatExportsOnlyOneOfTheCallsIsNeverCalled() = runBlocking {
        install(code = """globalThis.extension = { async setProgress(id) { await http.get("https://example.org/set/" + id); } };""")
        lib.pushProgress(book, "c2", 90_500, finished = false)
        pull()
        assertEquals(emptyList(), server.calls)
    }

    @Test fun aSourceClockBehindStillWinsOnceItsPlaceChanges() = runBlocking {
        install()
        lib.recordPartProgress(book, PartRef("c1", 1, 3, "parts"), 100_000, 600_000)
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
        lib.recordPartProgress(book, PartRef("c3", 3, 3, "parts"), 40_000, 300_000)
        pull()
        assertEquals("c3" to 40_000L, resumesAt())
    }

    @Test fun theEchoOfTheLastPushDoesNotMoveTheListenerBack() = runBlocking {
        install()
        server.clock = 5
        lib.pushProgress(book, "c2", 100_000, finished = false)
        lib.recordPartProgress(book, PartRef("c2", 2, 3, "parts"), 200_000, 1_200_000)
        pull()
        assertEquals("c2" to 200_000L, resumesAt())
        assertTrue(server.calls.last().startsWith("progress/"))
    }
}
