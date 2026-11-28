package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// why: a failed loadfile leaves mpv idle and never sets `path`
private class IdleMpv : MpvPort {
    val props = mutableMapOf("mute" to "no", "volume" to "100", "pause" to "yes", "speed" to "1", "idle-active" to "yes")
    override fun get(name: String) = props[name]
    override fun set(name: String, value: String) {
        props[name] = value
    }
    override fun command(c: String) {}
    override fun load(path: String) {}
    override fun stop() {}
    override fun close() {}
}

class MpvEngineErrorTest {
    @Test fun aLoadThatNeverOpensReportsAnErrorAfterTheGrace() {
        var now = 0L
        val engine = MpvEngine(CoroutineScope(UnconfinedTestDispatcher()), IdleMpv(), autoPoll = false, nanoTime = { now })
        engine.load(MediaSource("https://example.invalid/v.mp4", kind = StreamKind.PROGRESSIVE, title = "t"))
        now = 1_000_000_000L
        engine.poll()
        assertNull(engine.state.value.error)
        now = 3_000_000_000L
        engine.poll()
        assertNotNull(engine.state.value.error)
        assertEquals(false, engine.state.value.buffering)
        assertTrue(engine.state.value.loaded)
    }

    @Test fun aSlowHlsMasterFetchDoesNotCountAgainstTheGrace() {
        var now = 0L
        val scheduler = TestCoroutineScheduler()
        val io = StandardTestDispatcher(scheduler)
        val master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000,RESOLUTION=640x360\nlow.m3u8\n"
        val engine = MpvEngine(CoroutineScope(io), IdleMpv(), autoPoll = false, fetch = { _, _, _ -> master }, io = io, nanoTime = { now })
        engine.load(MediaSource("https://example.invalid/master.m3u8", kind = StreamKind.HLS, title = "t"))
        now = 3_000_000_000L
        engine.poll()
        assertNull(engine.state.value.error)
        scheduler.runCurrent()
        now = 4_000_000_000L
        engine.poll()
        assertNull(engine.state.value.error)
        now = 5_500_000_000L
        engine.poll()
        assertNotNull(engine.state.value.error)
    }
}
