package io.gitlab.marcosfariasdev.tyba.desktop.player

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A libmpv handle that answers with [events] in order (then none), records commands, and refuses the ones in [rejects]. */
private class ScriptedMpv(vararg events: MpvEvent, private val opens: Boolean = true, private val rejects: Set<String> = emptySet()) : PreviewMpv {
    private val queue = ArrayDeque(events.toList())
    val commands = mutableListOf<String>()
    var openings = 0
    var closed = false
    var waits = 0
    override fun open(options: Map<String, String>): Boolean {
        openings++
        return opens && options["vo"] == "null" && options["pause"] == "yes"
    }
    override fun command(c: String): Boolean {
        commands += c
        return rejects.none { c.startsWith(it) }
    }
    override fun nextEvent(timeoutSeconds: Double): MpvEvent {
        if (timeoutSeconds > 0) waits++
        return queue.removeFirstOrNull() ?: MpvEvent(MPV_EVENT_NONE)
    }
    override fun close() {
        closed = true
    }
}

class LibMpvPreviewDecoderTest {
    private val clip = File("/tmp/clip.mkv")
    private val out = File("/tmp/frame.jpg")
    private var now = 0L
    private fun decoder(mpv: PreviewMpv) = LibMpvPreviewDecoder(mpv) { now.also { now += 100_000_000 } }

    @Test fun loadsTheClipPausedAndShootsItsFirstPicture() {
        val mpv = ScriptedMpv(MpvEvent(MPV_EVENT_END_FILE, endReason = 2), MpvEvent(MPV_EVENT_NONE), MpvEvent(8), MpvEvent(MPV_EVENT_PLAYBACK_RESTART))
        assertTrue(decoder(mpv).firstFrame(clip, out))
        assertEquals(listOf("loadfile \"/tmp/clip.mkv\"", "screenshot-to-file \"/tmp/frame.jpg\" video", "stop"), mpv.commands)
    }

    @Test fun aClipThatFailsToOpenHasNoFrame() {
        val mpv = ScriptedMpv(MpvEvent(MPV_EVENT_NONE), MpvEvent(MPV_EVENT_END_FILE, endReason = MPV_END_FILE_ERROR))
        assertFalse(decoder(mpv).firstFrame(clip, out))
        assertEquals("stop", mpv.commands.last())
    }

    @Test fun givesUpAfterASecondWithoutAPicture() {
        val mpv = ScriptedMpv()
        assertFalse(decoder(mpv).firstFrame(clip, out))
        assertTrue(mpv.waits in 9..10, "waited ${mpv.waits} times")
    }

    @Test fun opensOnceAndClosesTheHandle() {
        val mpv = ScriptedMpv(MpvEvent(MPV_EVENT_PLAYBACK_RESTART))
        val d = decoder(mpv)
        d.firstFrame(clip, out)
        d.firstFrame(clip, out)
        d.close()
        assertEquals(1, mpv.openings)
        assertTrue(mpv.closed)
    }

    @Test fun warmingOpensTheHandleBeforeTheFirstFrame() {
        val mpv = ScriptedMpv(MpvEvent(MPV_EVENT_PLAYBACK_RESTART))
        val d = decoder(mpv)
        d.warm()
        assertEquals(1, mpv.openings)
        assertTrue(mpv.commands.isEmpty())
        d.firstFrame(clip, out)
        assertEquals(1, mpv.openings)
    }

    @Test fun noFrameWithoutLibmpvOrWhenTheLoadIsRefused() {
        assertFalse(decoder(ScriptedMpv(opens = false)).firstFrame(clip, out))
        val refused = ScriptedMpv(MpvEvent(MPV_EVENT_PLAYBACK_RESTART), rejects = setOf("loadfile"))
        assertFalse(decoder(refused).firstFrame(clip, out))
        assertEquals(1, refused.commands.size)
    }
}
