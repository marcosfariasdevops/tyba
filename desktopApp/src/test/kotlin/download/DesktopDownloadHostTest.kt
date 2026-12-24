package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

    @Test fun cancellingKillsARunningProcessAtOnce() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        val pidFile = File(dir, "pid")
        val script = File(dir, "fake-ffmpeg").apply {
            writeText("#!/bin/sh\necho \$\$ > '${pidFile.path}'\nexec sleep 60\n")
            setExecutable(true)
        }
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), network, ffmpeg = script.path, ioDispatcher = threads.dispatcher)
        val job = launch(threads.dispatcher) { host.mux("v".toPath(), "a".toPath(), File(dir, "out.mkv").toOkioPath()) }
        withTimeout(5_000) { while (pidFile.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() == null) kotlinx.coroutines.delay(20) }
        val handle = ProcessHandle.of(pidFile.readText().trim().toLong()).get()
        withTimeout(5_000) { job.cancelAndJoin() }
        withTimeout(5_000) { while (handle.isAlive) kotlinx.coroutines.delay(20) }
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
            val job = launch(threads.dispatcher + SupervisorJob()) {
                try {
                    host.mux("v".toPath(), "a".toPath(), File(dir, "out.mkv").toOkioPath())
                } catch (e: Throwable) {
                    failure.complete(e)
                    throw e
                }
            }
            kotlinx.coroutines.delay(30)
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
        withTimeout(5_000) { while (pidFile.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() == null) kotlinx.coroutines.delay(20) }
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
