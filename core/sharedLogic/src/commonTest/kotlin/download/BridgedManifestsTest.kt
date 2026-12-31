package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ConnectionUpstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.writeHead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val MANIFEST = "https://h.example/m.m3u8"

class BridgedManifestsTest {
    private val engine = FakeNetworkEngine(HttpStatusCode.OK)
    private val proxies = FakeLoopbackProxies()
    private val calls = mutableListOf<String>()
    private val asked = mutableListOf<String>()
    private var reading: () -> Unit = {}
    private var saving: (proceed: (Long) -> Boolean) -> Unit = { val _ = it(0) }

    private val copier = object : ManifestCopier {
        override fun streams(url: String, proxy: String, proceed: () -> Boolean): List<ManifestStream> {
            calls += "streams $url $proxy"
            reading()
            return listOf(ManifestStream(0, "video", 1080, null), ManifestStream(1, "video", 720, null), ManifestStream(2, "audio", null, null))
        }

        override fun save(url: String, proxy: String, indexes: List<Int>, out: Path, proceed: (written: Long) -> Boolean) {
            calls += "save $url $indexes $out"
            saving(proceed)
        }
    }
    private val manifests = BridgedManifests(AppNetwork { engine }, proxies, copier)

    /** What FFmpeg does with the proxy, which hands over a request in origin form. */
    private fun get(path: String, port: Int = 443): String = runBlocking {
        val connection = (proxies.opened.last().dial("h.example", port) as ConnectionUpstream).connection
        connection.output.writeHead("GET $path HTTP/1.1\r\nCookie: theirs\r\n\r\n")
        connection.use { it.input.readBuffer().readByteArray() }.decodeToString().substringBefore("\r\n")
    }

    private suspend fun fetch(maxHeight: Int? = 720, audioOnly: Boolean = false, onProgress: (Long) -> Unit = {}) = manifests.fetch(MANIFEST, mapOf("Cookie" to "ours"), maxHeight, audioOnly, "/o.part".toPath(), onProgress)

    @Test fun theCopierGetsTheProxyAndPlainAddresses() = runTest {
        engine.answer = {
            asked += "${it.url} ${it.headers["Cookie"]}"
            respond("segment")
        }
        val progress = mutableListOf<Long>()
        saving = { proceed ->
            assertEquals("HTTP/1.1 200 OK", get("/1.ts"))
            assertTrue(listOf(0L, 70_000L, 80_000L, 200_000L).all(proceed))
        }
        fetch(onProgress = progress::add)
        val proxy = proxies.opened.single()
        assertEquals(listOf("streams http://h.example:443/m.m3u8 ${proxy.address()}", "save http://h.example:443/m.m3u8 [1, 2] /o.part"), calls)
        assertEquals(listOf("https://h.example/1.ts ours"), asked)
        assertEquals(listOf(70_000L, 200_000L), progress)
        assertTrue(proxy.isClosed)
    }

    @Test fun aSegmentThatDoesNotArriveFailsTheDownload() = runTest {
        var tries = 0
        engine.answer = { respond("", if (it.url.encodedPath == "/busy.ts" && tries++ == 1) HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable) }
        saving = { proceed ->
            assertEquals("HTTP/1.1 200 OK", get("/busy.ts"))
            assertTrue(proceed(0))
            get("/gone.ts")
            assertEquals(false, proceed(0))
        }
        assertTrue("h.example" in assertFailsWith<IOException> { fetch() }.message.orEmpty())
        // why: FFmpeg stopped by the loss says only that it was stopped
        saving = { proceed ->
            get("/gone.ts")
            if (!proceed(0)) throw IOException("stopped")
        }
        assertTrue("h.example" in assertFailsWith<IOException> { fetch() }.message.orEmpty())
        saving = { throw IOException("disk full") }
        assertEquals("disk full", assertFailsWith<IOException> { fetch() }.message)
        assertTrue(proxies.opened.all { it.isClosed })
    }

    // why: FFmpeg opens every variant, and once it writes it reads on only those it saves
    @Test fun aVariantThatIsNotSavedMayLackASegment() = runTest {
        engine.answer = {
            when (it.url.encodedPath) {
                "/m.m3u8" -> respond("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=9\nhigh.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=8\nlow.m3u8\n")
                "/high.m3u8", "/low.m3u8" -> respond("#EXTM3U\n" + (1..3).joinToString("") { n -> "#EXTINF:4,\n${it.url.encodedPath.drop(1).take(3)}$n.ts\n" } + "#EXT-X-ENDLIST\n")
                "/low1.ts" -> respond("", HttpStatusCode.NotFound)
                else -> respond("segment")
            }
        }
        var more = "/hig2.ts"
        saving = { proceed ->
            for (path in listOf("/m.m3u8", "/high.m3u8", "/low.m3u8", "/hig1.ts", "/low1.ts")) get(path)
            assertTrue(proceed(1))
            get(more)
        }
        fetch()
        more = "/low2.ts"
        assertTrue("answered 404" in assertFailsWith<IOException> { fetch() }.message.orEmpty())
    }

    @Test fun aSegmentWithoutTlsFailsTheDownload() = runTest {
        saving = { get("/1.ts", port = 80) }
        assertTrue("h.example is not encrypted" in assertFailsWith<IOException> { fetch() }.message.orEmpty())
    }

    @Test fun aRedirectThatLeadsNowhereFailsTheDownload() = runTest {
        for (location in listOf("ftp://h.example/1.ts", null)) {
            engine.answer = { respond("", HttpStatusCode.Found, location?.let { headersOf(HttpHeaders.Location, it) } ?: headersOf()) }
            saving = { get("/1.ts") }
            assertTrue("redirects to no address" in assertFailsWith<IOException> { fetch() }.message.orEmpty())
        }
    }

    @Test fun aVariantWithoutTlsIsLeftOut() = runTest {
        engine.answer = { respond("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=9\nhttp://h.example/plain.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=8\nlow.m3u8\n") }
        reading = {
            get("/m.m3u8")
            get("/plain.m3u8", port = 80)
        }
        saving = { assertEquals("HTTP/1.1 404 Not Found", get("/plain.m3u8", port = 80)) }
        fetch()
    }

    @Test fun onlyAWholeDownloadLeavesAFile() = runTest {
        val out = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-manifest-${Random.nextLong()}"
        saving = { FileSystem.SYSTEM.write(out) { writeUtf8("media") } }
        manifests.fetch(MANIFEST, emptyMap(), null, false, out) {}
        assertTrue(FileSystem.SYSTEM.exists(out))
        saving = { throw IOException("disk full") }
        assertFailsWith<IOException> { manifests.fetch(MANIFEST, emptyMap(), null, false, out) {} }
        assertFalse(FileSystem.SYSTEM.exists(out))
    }

    @Test fun aRelayedSourceNeverTakesTheAppsRoute() = runTest {
        val relay = RelayProxy("d", "Desk", FakeLoopbackProxies(HttpStatusCode.OK)) { _, _ -> error("no dial") }
        saving = { assertEquals("HTTP/1.1 200 OK", get("/1.ts")) }
        withContext(RelayContext(relay)) { fetch() }
        assertEquals(emptyList(), engine.clients.toList())
    }

    @Test fun cancellingStopsTheCopy() = runTest {
        val started = CompletableDeferred<Unit>()
        saving = { proceed ->
            started.complete(Unit)
            do {
                val goesOn = proceed(0)
            } while (goesOn)
            throw IOException("stopped")
        }
        val job = launch { fetch() }
        started.await()
        job.cancelAndJoin()
        assertTrue(job.isCancelled && proxies.opened.single().isClosed)
    }

    @Test fun whatIsNotEncryptedOrHasNoStreamsIsRefused() = runTest {
        assertFailsWith<IOException> { manifests.fetch("http://h.example/m.m3u8", emptyMap(), null, false, "/o".toPath()) {} }
        assertEquals(0, proxies.opened.size)
        val empty = object : ManifestCopier by copier {
            override fun streams(url: String, proxy: String, proceed: () -> Boolean): List<ManifestStream> = emptyList()
        }
        val failure = assertFailsWith<IOException> { BridgedManifests(AppNetwork { engine }, proxies, empty).fetch(MANIFEST, emptyMap(), null, false, "/o".toPath()) {} }
        assertEquals("no streams in manifest", failure.message)
    }
}
