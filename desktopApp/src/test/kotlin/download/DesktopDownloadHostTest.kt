package io.gitlab.marcosfariasdev.tyba.desktop.download

import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.io.path.createTempDirectory
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class DesktopDownloadHostTest {
    @Test fun unmeteredFollowsTheFlag() {
        val metered = MutableStateFlow(false)
        val host = DesktopDownloadHost(File("."), metered)
        assertEquals(true, host.unmetered())
        metered.value = true
        assertEquals(false, host.unmetered())
        assertNotNull(host.manifests)
    }

    @Test fun cancellingKillsARunningProcessAtOnce() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        val pidFile = File(dir, "pid")
        val script = File(dir, "fake-ffmpeg").apply {
            writeText("#!/bin/sh\necho \$\$ > '${pidFile.path}'\nexec sleep 60\n")
            setExecutable(true)
        }
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), ffmpeg = script.path)
        val job = launch(Dispatchers.Default) { host.mux(File("v"), File("a"), File(dir, "out.mkv")) }
        withTimeout(5_000) { while (pidFile.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() == null) kotlinx.coroutines.delay(20) }
        val handle = ProcessHandle.of(pidFile.readText().trim().toLong()).get()
        withTimeout(5_000) { job.cancelAndJoin() }
        withTimeout(5_000) { while (handle.isAlive) kotlinx.coroutines.delay(20) }
        assertTrue(!handle.isAlive)
    }

    @Test fun cancellingBeforeTheKillerHasAThreadStillKillsTheProcess() = runBlocking {
        val dir = createTempDirectory("ffmpeg").toFile().also { it.deleteOnExit() }
        val pidFile = File(dir, "pid")
        val script = File(dir, "fake-ffmpeg").apply {
            writeText("#!/bin/sh\necho \$\$ > '${pidFile.path}'\nexec sleep 60\n")
            setExecutable(true)
        }
        // why: holding every IO thread but the one mux runs on keeps the killer waiting for a thread when the cancel lands, as on a loaded runner
        val spare = maxOf(64, Runtime.getRuntime().availableProcessors()) - 1
        val gate = java.util.concurrent.CountDownLatch(1)
        val held = java.util.concurrent.CountDownLatch(spare)
        val blockers = List(spare) { launch(Dispatchers.IO) { held.countDown(); gate.await() } }
        held.await()
        val host = DesktopDownloadHost(dir, MutableStateFlow(false), ffmpeg = script.path)
        val job = launch(Dispatchers.Default) { host.mux(File("v"), File("a"), File(dir, "out.mkv")) }
        withTimeout(5_000) { while (pidFile.takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull() == null) kotlinx.coroutines.delay(20) }
        val handle = ProcessHandle.of(pidFile.readText().trim().toLong()).get()
        job.cancel()
        gate.countDown()
        try { withTimeout(5_000) { job.join() } } finally { handle.destroyForcibly() }
        blockers.forEach { it.join() }
        assertTrue(!handle.isAlive)
    }
}
