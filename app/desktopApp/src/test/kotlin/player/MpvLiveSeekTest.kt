package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A libmpv stand-in that records commands and loads, and numbers playlist entries like mpv. */
private class RecordingMpv : MpvPort {
    val props = mutableMapOf("mute" to "no", "volume" to "100", "pause" to "no")
    val commands = mutableListOf<String>()
    val loads = mutableListOf<Pair<String, String?>>()
    private var entry = 0
    override fun get(name: String) = props[name]
    override fun set(name: String, value: String) {
        props[name] = value
    }
    override fun command(c: String) {
        commands += c
    }
    override fun load(path: String) {
        loads += path to props["demuxer-lavf-o"]
        props["path"] = path
        props["playlist/0/id"] = "${++entry}"
        props.remove("time-pos")
    }
    override fun stop() {}
    override fun close() {}

    fun playing(seconds: Double, cachedUpTo: Double = seconds) {
        props["time-pos"] = "$seconds"
        props["core-idle"] = "no"
        props["demuxer-cache-state"] = """{"seekable-ranges":[{"start":0.0,"end":$cachedUpTo}]}"""
    }
}

class MpvLiveSeekTest {
    private val playlist = "#EXTM3U\n" + "#EXTINF:5.0,\nseg.ts\n".repeat(720)
    private var now = 0L
    private val mpv = RecordingMpv()
    private val engine = inlineEngine()

    private fun inlineEngine(): MpvEngine {
        val dispatcher = UnconfinedTestDispatcher()
        return MpvEngine(CoroutineScope(dispatcher), mpv, autoPoll = false, fetch = { _, _, _ -> playlist }, io = dispatcher, nanoTime = { now })
    }
    private val hour = 3_600_000L

    private fun openLive() {
        engine.load(MediaSource("https://h/live.m3u8", StreamKind.HLS, live = true, title = "live"))
        mpv.playing(1.0)
        engine.poll()
    }

    @Test fun reportsThePlaylistWindowFromTheEdge() {
        openLive()
        val s = engine.state.value
        assertEquals(hour, s.durationMillis)
        assertEquals(hour - 15_000 + 1_000, s.positionMillis)
        assertEquals(10_000, s.seekableStartMillis)
        assertTrue(s.atLiveEdge)
    }

    @Test fun theWindowSlidesWithTheClock() {
        openLive()
        now += 60_000_000_000
        engine.poll()
        assertEquals(hour + 60_000, engine.state.value.durationMillis)
        assertEquals(70_000, engine.state.value.seekableStartMillis)
    }

    @Test fun aSeekOutsideTheCacheReopensThatFarBack() {
        openLive()
        assertEquals(demuxerOptions(), mpv.loads.first().second)
        engine.seekTo(600_000)
        assertEquals(demuxerOptions(liveBack = 600), mpv.loads.last().second)
        assertEquals(600_000, engine.state.value.positionMillis)
        mpv.playing(0.5)
        engine.poll()
        assertEquals(600_500, engine.state.value.positionMillis)
        assertEquals(false, engine.state.value.atLiveEdge)
    }

    @Test fun aSeekInsideTheCacheSeeksInPlace() {
        openLive()
        engine.seekTo(600_000)
        mpv.playing(2.0, cachedUpTo = 30.0)
        engine.poll()
        engine.seekTo(610_000)
        assertEquals("seek 10.0 absolute", mpv.commands.last())
        assertEquals(2, mpv.loads.size)
    }

    @Test fun aPollOfThePreviousOpenIsIgnored() {
        openLive()
        mpv.playing(1.0)
        engine.seekTo(600_000)
        mpv.props["playlist/0/id"] = "1"
        mpv.playing(9.0)
        engine.poll()
        assertEquals(600_000, engine.state.value.positionMillis)
    }

    @Test fun goLiveReopensAtTheDefaultDistance() {
        openLive()
        engine.seekTo(600_000)
        mpv.playing(0.5)
        engine.poll()
        engine.seekToLiveEdge()
        assertEquals(demuxerOptions(liveBack = 3), mpv.loads.last().second)
    }

    @Test fun aSeekBeforeTheWindowStopsAtItsStart() {
        openLive()
        engine.seekTo(0)
        assertEquals(demuxerOptions(liveBack = 718), mpv.loads.last().second)
    }
}
