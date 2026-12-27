package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class CachedFramesTest {
    private val clip = tempDirectory("cached-frames") / "deep" / "clip.mkv"
    private val picture = rawPicture(mapOf("w" to 1L, "h" to 1L, "stride" to 4L), ByteArray(4))
    private val mpv = FakePreviewMpv(picture)
    private val time = TestTimeSource()
    private val dumped = mutableListOf<Long>()

    private fun TestScope.frames(dump: (Long, String) -> Boolean = ::write) = CachedFrames(dump, mpv, clip, StandardTestDispatcher(testScheduler), time)

    /** What the playing mpv does with its cache. */
    private fun write(millis: Long, path: String): Boolean {
        assertEquals("$clip", path)
        assertFalse(systemFileSystem().exists(clip), "a clip is written over the last one")
        dumped += millis
        systemFileSystem().write(clip) { writeUtf8("clip") }
        return true
    }

    @Test fun `a frame is the first picture of the clip the player wrote`() = runTest {
        assertSame(picture, frames().grab(10_000))

        assertEquals(listOf(10_000L), dumped)
        assertEquals(listOf("start", "load $clip", "picture", "stop"), mpv.seen)
        assertFalse(systemFileSystem().exists(clip), "the clip is gone after the frame")
    }

    @Test fun `a time the player does not hold opens nothing`() = runTest {
        assertNull(frames { _, _ -> false }.grab(10_000))

        assertEquals(emptyList(), mpv.seen.filter { it != "start" })
    }

    @Test fun `a clip that was not written or is empty opens nothing`() = runTest {
        assertNull(frames { _, _ -> true }.grab(10_000))
        assertNull(
            frames { _, _ ->
                systemFileSystem().write(clip) {}
                true
            }.grab(10_000),
        )

        assertEquals(emptyList(), mpv.seen.filter { it != "start" })
        assertFalse(systemFileSystem().exists(clip))
    }

    @Test fun `a clip without a picture gives no frame and is closed and removed`() = runTest {
        mpv.onLoad = listOf(PreviewEvent.OTHER, PreviewEvent.FAILED)

        assertNull(frames().grab(10_000))

        assertEquals(listOf("start", "load $clip", "stop"), mpv.seen)
        assertFalse(systemFileSystem().exists(clip))
    }

    @Test fun `a clip that never shows a picture is given up after a second`() = runTest {
        mpv.onLoad = emptyList()
        val waits = mutableListOf<Duration>()
        mpv.onWait = {
            waits += it
            time += it
        }

        assertNull(frames().grab(10_000))

        assertEquals(Duration.ZERO, waits.first(), "it waited for what is left of an earlier clip")
        assertEquals(1.seconds, waits.fold(Duration.ZERO, Duration::plus))
        assertEquals("stop", mpv.seen.last())
    }

    @Test fun `what an earlier clip still reports is not taken for this one`() = runTest {
        mpv.events += listOf(PreviewEvent.PICTURE, PreviewEvent.FAILED)
        mpv.onLoad = listOf(PreviewEvent.FAILED)

        assertNull(frames().grab(10_000))
        assertFalse("picture" in mpv.seen)
    }

    @Test fun `without a second player nothing is written`() = runTest {
        mpv.starts = false

        assertNull(frames().grab(10_000))
        assertEquals(emptyList(), dumped)
    }

    @Test fun `a folder that cannot be made gives no frame`() = runTest {
        val file = tempDirectory("cached-frames") / "file"
        systemFileSystem().write(file) { writeUtf8("in the way") }
        val frames = CachedFrames(::write, mpv, file / "seek" / "clip.mkv", StandardTestDispatcher(testScheduler), time)

        assertNull(frames.grab(10_000))
        assertEquals(emptyList(), dumped)
    }

    @Test fun `warming starts the player`() = runTest {
        frames().warm()

        assertEquals(listOf("start"), mpv.seen)
    }
}
