package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayProxy
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.util.concurrent.CopyOnWriteArraySet
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopDownloadHostTest {
    private val threads = TestThreads(16)
    private val network = AppNetwork(OkHttpNetworkEngine)

    @AfterTest fun closeThreads() = threads.close()

    @Test fun unmeteredFollowsTheFlag() {
        val metered = MutableStateFlow(false)
        val host = DesktopDownloadHost(File("."), metered, network)
        assertEquals(true, host.unmetered())
        metered.value = true
        assertEquals(false, host.unmetered())
        assertNotNull(host.manifests)
    }

    @Test fun theFreeSpaceOfAFolderNotMadeYetIsItsParents() = runBlocking {
        val dir = createTempDirectory("free").toFile().also { it.deleteOnExit() }
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, ioDispatcher = threads.dispatcher)
        assertTrue(assertNotNull(host.freeBytes(File(dir, "later/downloads").toOkioPath())) > 0)
    }

    // why: #1668, what ffmpeg opens by itself goes to its http_proxy, so that has to be the bridge whatever the environment and the item say
    @Test fun aManifestGivesFfmpegTheBridgeAndNothingElse() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        fun script(name: String, then: String) = File(dir, name).apply {
            writeText("#!/bin/sh\nenv > '${dir.path}/$name.env'\nprintf '%s\\n' \"\$@\" > '${dir.path}/$name.args'\n$then\n")
            setExecutable(true)
        }
        val probe = script("probe", "printf '[STREAM]\\nindex=0\\ncodec_type=video\\nheight=720\\n[/STREAM]\\n'")
        val ffmpeg = script("ffmpeg", "echo total_size=42")
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, ffmpeg.path, probe.path, threads.dispatcher)
        var bytes = 0L
        host.manifests.fetch("https://h.example/m.m3u8", mapOf("Referer" to "https://secret.example"), null, false, File(dir, "o.mkv").toOkioPath()) { bytes = it }
        assertEquals(42, bytes)
        listOf("probe", "ffmpeg").forEach { name ->
            val environment = File(dir, "$name.env").readLines().associate { it.substringBefore('=').lowercase() to it.substringAfter('=') }
            assertTrue(assertNotNull(environment["http_proxy"]).matches(Regex("http://tyba:[^@]+@127\\.0\\.0\\.1:\\d+")), "$environment")
            assertEquals(null, environment["no_proxy"])
            val args = File(dir, "$name.args").readLines()
            assertEquals("http://h.example:443/m.m3u8", args[args.indexOf("-i") + 1])
            assertTrue(args.none { "secret" in it }, "$args")
        }
    }

    // why: FFmpeg 7.1.1 and later refuse an HLS segment not named as media, which the player takes (#2400)
    @Test fun aPlaylistRefusedForItsSegmentNamesIsReadWithoutThatCheck() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        val probe = script(dir, "probe", "case \"$*\" in *-extension_picky*) printf '[STREAM]\\nindex=0\\ncodec_type=video\\n[/STREAM]\\n';; *) echo 'mismatches allowed extensions in url x0.jpg' >&2; printf '%03000d' 0 >&2; exit 1;; esac")
        val ffmpeg = script(dir, "ffmpeg", "printf '%s\\n' \"$@\" > '${dir.path}/args'")
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, ffmpeg.path, probe.path, threads.dispatcher)
        host.manifests.fetch("https://h.example/m.m3u8", emptyMap(), null, false, File(dir, "o.mkv").toOkioPath()) {}
        val args = File(dir, "args").readLines()
        assertEquals("0", args[args.indexOf("-extension_picky") + 1])
        assertTrue(args.indexOf("-extension_picky") < args.indexOf("-i"), "$args")
    }

    // why: of a master playlist with every segment refused, ffprobe lists no stream and exits with 0 (#2400)
    @Test fun aMasterPlaylistThatListsNoStreamForItsSegmentNamesIsReadAgain() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        val probe = script(dir, "probe", "case \"$*\" in *-extension_picky*) printf '[STREAM]\\nindex=0\\ncodec_type=video\\n[/STREAM]\\n';; *) echo 'URL x0.jpg is not in allowed_segment_extensions' >&2; printf '[FORMAT]\\nformat_name=hls\\n[/FORMAT]\\n';; esac")
        val ffmpeg = script(dir, "ffmpeg", "printf '%s\\n' \"$@\" > '${dir.path}/args'")
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, ffmpeg.path, probe.path, threads.dispatcher)
        host.manifests.fetch("https://h.example/m.m3u8", emptyMap(), null, false, File(dir, "o.mkv").toOkioPath()) {}
        assertTrue("-extension_picky" in File(dir, "args").readLines())
    }

    // why: an older FFmpeg has no such option and stops at it, and neither has its DASH reader
    @Test fun anyOtherRefusalIsNotReadAgain() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        val probe = script(dir, "probe", "echo asked >> '${dir.path}/asked'; echo 'Server returned 403 Forbidden' >&2; exit 1")
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, probe.path, probe.path, threads.dispatcher)
        val failure = assertFailsWith<IOException> { host.manifests.fetch("https://h.example/m.m3u8", emptyMap(), null, false, File(dir, "o.mkv").toOkioPath()) {} }
        assertTrue("403" in failure.message.orEmpty(), "$failure")
        assertEquals(1, File(dir, "asked").readLines().size)
    }

    private fun script(dir: File, name: String, body: String) = File(dir, name).apply {
        writeText("#!/bin/sh\n$body\n")
        setExecutable(true)
    }

    @Test fun aDashManifestIsReadOnceForEachTrack() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        val probe = File(dir, "probe").apply { writeText("#!/bin/sh\nprintf '[STREAM]\\nindex=0\\ncodec_type=video\\n[/STREAM]\\n[STREAM]\\nindex=1\\ncodec_type=audio\\n[/STREAM]\\n[FORMAT]\\nformat_name=dash\\n[/FORMAT]\\n'\n") }
        val ffmpeg = File(dir, "ffmpeg").apply { writeText("#!/bin/sh\nprintf '%s\\n' \"\$@\" > '${dir.path}/args'\n") }
        listOf(probe, ffmpeg).forEach { it.setExecutable(true) }
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, ffmpeg.path, probe.path, threads.dispatcher)
        host.manifests.fetch("https://h.example/m.mpd", emptyMap(), null, false, File(dir, "o.mkv").toOkioPath()) {}
        val args = File(dir, "args").readLines().zipWithNext()
        assertEquals(listOf("http://h.example:443/m.mpd", "http://h.example:443/m.mpd"), args.filter { it.first == "-i" }.map { it.second })
        assertEquals(listOf("0:0", "1:1"), args.filter { it.first == "-map" }.map { it.second })
    }

    // why: #1668, ffmpeg ends well after a segment it could not open; the relay is the only route here, and it reaches nothing
    @Test fun aManifestGoesThroughTheRelayAndFailsWhenAPartDoesNotArrive() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        val probe = File(dir, "probe").apply { writeText("#!/bin/sh\nprintf '[STREAM]\\nindex=0\\ncodec_type=video\\n[/STREAM]\\n'\n") }
        val ffmpeg = File(dir, "ffmpeg").apply { writeText("#!/bin/sh\necho \"\$http_proxy\" > '${dir.path}/tmp'\nmv '${dir.path}/tmp' '${dir.path}/proxy'\nwhile [ ! -e '${dir.path}/asked' ]; do sleep 0.05; done\n") }
        listOf(probe, ffmpeg).forEach { it.setExecutable(true) }
        val dialled = CopyOnWriteArraySet<String>()
        val relay = RelayProxy("d", "Desktop", SocketLoopbackProxies(network)) { host, port ->
            dialled += "$host:$port"
            throw IOException("nothing there")
        }
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, ffmpeg.path, probe.path, threads.dispatcher)
        val fetch = CoroutineScope(threads.dispatcher + RelayContext(relay)).async {
            host.manifests.fetch("https://h.example/m.m3u8", emptyMap(), null, false, File(dir, "o.mkv").toOkioPath()) {}
        }
        withTimeout(10_000) { while (!File(dir, "proxy").exists()) delay(20) }
        val bridge = URI(File(dir, "proxy").readText().trim())
        val (user, password) = bridge.userInfo.split(":")
        val segment = Request.Builder().url("http://h.example:443/1.ts").header("Proxy-Authorization", Credentials.basic(user, password)).build()
        OkHttpClient.Builder().proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(bridge.host, bridge.port))).build().newCall(segment).execute().use { assertEquals(502, it.code) }
        File(dir, "asked").createNewFile()
        val failure = withTimeout(10_000) { assertFailsWith<IOException> { fetch.await() } }
        assertTrue("h.example" in failure.message.orEmpty(), "$failure")
        assertEquals(setOf("h.example:443"), dialled)
    }

    @Test fun cancellingKillsARunningProcessAtOnce() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        val pidFile = File(dir, "pid")
        val script = File(dir, "fake-ffmpeg").apply {
            writeText("#!/bin/sh\necho \$\$ > '${pidFile.path}'\nexec sleep 60\n")
            setExecutable(true)
        }
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, ffmpeg = script.path, ioDispatcher = threads.dispatcher)
        val job = launch(threads.dispatcher) { host.mux("v".toPath(), "a".toPath(), File(dir, "out.mkv").toOkioPath()) }
        withTimeout(5_000) { while (pidFile.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() == null) delay(20) }
        val handle = ProcessHandle.of(pidFile.readText().trim().toLong()).get()
        withTimeout(5_000) { job.cancelAndJoin() }
        withTimeout(5_000) { while (handle.isAlive) delay(20) }
        assertTrue(!handle.isAlive)
    }

    @Test fun cancellingWhileReadingOutputCancelsWithoutAnIOException() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        // why: a process that keeps writing keeps the reader inside read() when the kill closes its stream
        val script = File(dir, "fake-ffmpeg").apply {
            writeText("#!/bin/sh\nexec yes progress\n")
            setExecutable(true)
        }
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, ffmpeg = script.path, ioDispatcher = threads.dispatcher)
        repeat(30) {
            val failure = CompletableDeferred<Throwable?>()
            val job = CoroutineScope(threads.dispatcher).launch {
                host.mux("v".toPath(), "a".toPath(), File(dir, "out.mkv").toOkioPath())
                failure.complete(null)
            }
            // why: a job that is cancelled and also fails ends with the failure, so an exception of the killed process still shows
            job.invokeOnCompletion(failure::complete)
            delay(30)
            withTimeout(5_000) { job.cancelAndJoin() }
            val e = failure.await()
            assertTrue(e is CancellationException, "cancelled run threw $e")
        }
    }

    @Test fun cancellingBeforeTheKillerHasAThreadStillKillsTheProcess() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        val pidFile = File(dir, "pid")
        val script = File(dir, "fake-ffmpeg").apply {
            writeText("#!/bin/sh\necho \$\$ > '${pidFile.path}'\nexec sleep 60\n")
            setExecutable(true)
        }
        // why: holding every pool thread but the one mux runs on keeps the killer waiting for a thread when the cancel lands, as on a loaded runner
        val spare = 15
        val gate = java.util.concurrent.CountDownLatch(1)
        val held = java.util.concurrent.CountDownLatch(spare)
        val blockers = List(spare) {
            launch(threads.dispatcher) {
                held.countDown()
                gate.await()
            }
        }
        held.await()
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, ffmpeg = script.path, ioDispatcher = threads.dispatcher)
        val job = launch(threads.dispatcher) { host.mux("v".toPath(), "a".toPath(), File(dir, "out.mkv").toOkioPath()) }
        withTimeout(5_000) { while (pidFile.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() == null) delay(20) }
        val handle = ProcessHandle.of(pidFile.readText().trim().toLong()).get()
        job.cancel()
        gate.countDown()
        try {
            withTimeout(5_000) { job.join() }
        } finally {
            handle.destroyForcibly()
        }
        blockers.forEach { it.join() }
        assertTrue(!handle.isAlive)
    }
}
