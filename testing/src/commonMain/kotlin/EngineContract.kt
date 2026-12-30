package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What every [PlayerEngine] must do the same; each engine's test extends this. */
@OptIn(ExperimentalCoroutinesApi::class)
public abstract class EngineContract {
    /** A fresh engine for one test. */
    protected abstract fun engine(): PlayerEngine

    /** Makes the loaded source start drawing frames and lets the engine publish its state. */
    protected abstract suspend fun startPlayback(e: PlayerEngine)

    /** Makes the loaded on-demand source reach its end and lets the engine publish its state. */
    protected abstract suspend fun reachEnd(e: PlayerEngine)

    /** Lets the engine publish what it does now, for one that asks its player at intervals. */
    protected open suspend fun publish(e: PlayerEngine) {}
    protected open fun source(n: Int): MediaSource = MediaSource(url = "file:///contract/$n.mp4", kind = StreamKind.PROGRESSIVE, title = "contract $n")

    @Test fun muteCarriesOverToTheNextSource() = runTest {
        val e = engine()
        e.load(source(1))
        e.setMuted(true)
        e.load(source(2))
        assertTrue(e.state.value.muted)
        startPlayback(e)
        assertTrue(e.state.value.muted)
        e.release()
    }

    @Test fun volumeCarriesOverToTheNextSource() = runTest {
        val e = engine()
        e.setVolume(0.3f)
        e.load(source(1))
        e.load(source(2))
        startPlayback(e)
        assertEquals(0.3f, e.state.value.volume, 0.001f)
        e.release()
    }

    @Test fun settingTheVolumeUnmutes() = runTest {
        val e = engine()
        e.load(source(1))
        e.setMuted(true)
        e.setVolume(0.5f)
        assertFalse(e.state.value.muted)
        assertEquals(0.5f, e.state.value.volume, 0.001f)
        e.release()
    }

    @Test fun startedOnlyOncePlaybackBegins() = runTest {
        val e = engine()
        e.load(source(1))
        assertFalse(e.state.value.started)
        startPlayback(e)
        assertTrue(e.state.value.started)
        e.load(source(2))
        assertFalse(e.state.value.started)
        e.release()
    }

    @Test fun renderedOnlyOnceTheFirstFrameIsDrawn() = runTest {
        val e = engine()
        e.load(source(1))
        assertFalse(e.state.value.rendered)
        startPlayback(e)
        assertTrue(e.state.value.rendered)
        e.load(source(2))
        assertFalse(e.state.value.rendered)
        e.release()
    }

    @Test fun captionsAddedWhileItPlaysAreOneMoreTrackOfThatSourceOnly() = runTest {
        val e = engine()
        e.load(source(1))
        startPlayback(e)
        val before = e.state.value
        e.addSubtitles(Subtitle("/contract/late one.vtt", "und", "Late", format = "vtt"), listOf(TranscriptCue(0, 1_000, "Hi")))
        publish(e)
        val after = e.state.value
        val late = after.subtitleTracks.single()
        assertEquals("Late" to "und", late.label to late.language)
        assertNull(after.selectedSubtitle)
        assertTrue(after.started && after.playing)
        assertEquals(before.positionMillis, after.positionMillis)
        e.selectSubtitle(late.id)
        publish(e)
        assertEquals(late.id, e.state.value.selectedSubtitle)
        e.load(source(2))
        startPlayback(e)
        assertEquals(emptyList(), e.state.value.subtitleTracks)
        e.release()
    }

    @Test fun captionsWithNewLinesStayTheTrackTheyAreAndTheOnesInUseStayInUse() = runTest {
        val e = engine()
        e.load(source(1))
        startPlayback(e)
        val (one, other) = listOf("One", "Other").map { Subtitle("/contract/$it.vtt", "und", it, format = "vtt") }
        e.addSubtitles(one, listOf(TranscriptCue(0, 1_000, "Hi")))
        e.addSubtitles(other, listOf(TranscriptCue(0, 1_000, "Hello")))
        publish(e)
        suspend fun picked(): String? {
            publish(e)
            val now = e.state.value
            assertEquals(listOf("One", "Other"), now.subtitleTracks.map { it.label })
            return now.subtitleTracks.firstOrNull { it.id == now.selectedSubtitle }?.label
        }
        e.updateSubtitles(one, listOf(TranscriptCue(0, 1_000, "Oi")))
        assertNull(picked())
        e.selectSubtitle(e.state.value.subtitleTracks.first { it.label == "One" }.id)
        assertEquals("One", picked())
        e.updateSubtitles(other, listOf(TranscriptCue(0, 1_000, "Olá")))
        assertEquals("One", picked())
        e.updateSubtitles(one, listOf(TranscriptCue(0, 1_000, "Oi!")))
        assertEquals("One", picked())
        // why: a line can come after the item that it was for
        e.load(source(2))
        startPlayback(e)
        e.updateSubtitles(one, listOf(TranscriptCue(0, 1_000, "Oi?")))
        publish(e)
        assertEquals(emptyList(), e.state.value.subtitleTracks)
        e.release()
    }

    @Test fun endedFiresOncePerSource() = runTest {
        val e = engine()
        val got = mutableListOf<EngineEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { e.events.collect { got += it } }
        e.load(source(1))
        startPlayback(e)
        reachEnd(e)
        reachEnd(e)
        assertEquals(1, got.count { it == EngineEvent.Ended })
        e.load(source(2))
        startPlayback(e)
        reachEnd(e)
        assertEquals(2, got.count { it == EngineEvent.Ended })
        e.release()
    }
}
