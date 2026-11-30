package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A libmpv stand-in whose demuxer cache holds [cached]; dump-cache writes the clip like mpv, and nothing else is fetched. */
private class CachingMpv(var cached: String) : MpvPort {
    val commands = mutableListOf<String>()
    val props = mutableMapOf("mute" to "no", "volume" to "100")
    override fun get(name: String) = if (name == "demuxer-cache-state") cached else props[name]
    override fun set(name: String, value: String) {
        props[name] = value
    }
    override fun command(c: String) {
        commands += c
        if (c.startsWith("dump-cache ")) File(c.substringAfter('"').removeSuffix("\"")).writeText("clip")
    }
    override fun load(path: String) {}
    override fun stop() {}
    override fun close() {}
}

class MpvFramesTest {
    private val dir = Files.createTempDirectory("mpv-frames").toFile()
    private val mpv = CachingMpv("""{"seekable-ranges":[{"start":0.0,"end":30.0},{"start":100.0,"end":120.0}]}""")
    private val engine = UnconfinedTestDispatcher().let { MpvEngine(CoroutineScope(it), mpv, autoPoll = false, io = it) }

    private fun play(audioOnly: Boolean = false) = engine.load(MediaSource("https://h/v.mp4", StreamKind.PROGRESSIVE, audioOnly = audioOnly, title = "v"))

    @Test fun readsEveryCachedRange() {
        assertEquals(listOf(0.0..30.0, 100.0..120.0), cachedRangesOf(mpv.cached))
        assertEquals(emptyList(), cachedRangesOf("""{"seekable-ranges":[]}"""))
        assertEquals(emptyList(), cachedRangesOf(null))
    }

    @Test fun aCachedTimeIsDumpedFromTheCache() {
        play()
        val clip = File(dir, "clip.mkv")
        assertTrue(engine.dumpCache(110_000, clip))
        assertEquals("dump-cache 110.0 110.1 ${quoted(clip.path)}", mpv.commands.last { it.startsWith("dump-cache") })
    }

    @Test fun anUncachedTimeIsNotDumped() {
        play()
        assertFalse(engine.dumpCache(60_000, File(dir, "clip.mkv")))
        assertTrue(mpv.commands.none { it.startsWith("dump-cache") })
    }

    @Test fun audioOnlyHasNoFrames() {
        play(audioOnly = true)
        assertFalse(engine.dumpCache(10_000, File(dir, "clip.mkv")))
    }

    @Test fun aFrameIsTheDecodersPictureOfTheClip() = runTest {
        play()
        val frames = MpvFrames(engine::dumpCache, { clip, out ->
            out.writeBytes(byteArrayOf(1, 2, 3))
            clip.isFile
        }, dir, UnconfinedTestDispatcher(testScheduler))
        assertContentEquals(byteArrayOf(1, 2, 3), frames.grab(10_000))
        assertNull(frames.grab(60_000))
        assertFalse(File(dir, "clip.mkv").exists(), "the clip is removed after each frame")
    }

    @Test fun noFrameWhenTheDecoderFindsNoPicture() = runTest {
        play()
        val frames = MpvFrames(engine::dumpCache, { _, _ -> false }, dir, UnconfinedTestDispatcher(testScheduler))
        assertNull(frames.grab(10_000))
    }

    @Test fun warmingStartsTheDecoder() = runTest {
        var warmed = 0
        val decoder = object : PreviewDecoder {
            override fun firstFrame(video: File, out: File) = false
            override fun warm() {
                warmed++
            }
        }
        MpvFrames(engine::dumpCache, decoder, dir, UnconfinedTestDispatcher(testScheduler)).warm()
        assertEquals(1, warmed)
    }
}
