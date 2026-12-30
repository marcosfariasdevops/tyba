package io.gitlab.marcosfariasdev.tyba.player

import android.app.Application
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/** Captions that come while an item plays: ExoPlayer takes them only with a new source, so the engine draws them itself. */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AddedCaptionsTest {
    private val lines = listOf(TranscriptCue(1_000, 3_000, "One"), TranscriptCue(2_000, 4_000, "Two"), TranscriptCue(6_000, 7_000, "Three"))
    private val transcript = Subtitle("/c/t.vtt", "und", "Transcript", format = "vtt")

    private fun engine(block: Media3Engine.() -> Unit) = Media3Engine(RuntimeEnvironment.getApplication(), AppNetwork(OkHttpNetworkEngine)).run {
        try {
            load(MediaSource("file:///none.mp3", StreamKind.PROGRESSIVE, title = "Episode", startMillis = 1_500))
            block()
        } finally {
            release()
        }
    }

    private fun Media3Engine.at(millis: Long): List<String> {
        seekTo(millis)
        shadowOf(Looper.getMainLooper()).idle()
        return cues.value
    }

    @Test fun linesAreTheOnesSpokenAtATime() {
        val captions = AddedCaptions(Track("added", "Transcript", "und"), lines.reversed())
        assertEquals(listOf(emptyList(), listOf("One"), listOf("One", "Two"), listOf("Two"), emptyList(), listOf("Three")), listOf(999L, 1_000, 2_000, 3_000, 4_000, 6_500).map(captions::at))
        assertEquals(listOf(1_000L, 2_000, 3_000, 6_000, 7_000, null), listOf(0L, 1_000, 2_500, 4_000, 6_000, 7_000).map(captions::nextChange))
    }

    @Test fun theyAreATrackOfWhatPlaysAndDoNotLoadItAgain() = engine {
        val playing = exo.currentMediaItem
        addSubtitles(transcript, lines)
        val track = state.value.subtitleTracks.single()
        assertEquals("Transcript" to "und", track.label to track.language)
        assertNull(state.value.selectedSubtitle)
        assertEquals(emptyList(), at(1_500))
        selectSubtitle(track.id)
        assertEquals(track.id, state.value.selectedSubtitle)
        assertEquals(listOf("One"), cues.value)
        assertEquals(listOf("One", "Two"), at(2_500))
        assertEquals(emptyList(), at(5_000))
        assertSame(playing, exo.currentMediaItem)
        assertEquals(5_000, exo.currentPosition)
    }

    @Test fun theyFollowTheDelayAndCanBeTurnedOff() = engine {
        addSubtitles(transcript, lines)
        selectSubtitle(state.value.subtitleTracks.single().id)
        setSubtitleDelay(4_000)
        assertEquals(listOf("One"), at(5_500))
        selectSubtitle(null)
        assertNull(state.value.selectedSubtitle)
        assertEquals(emptyList(), at(5_500))
    }

    @Test fun newLinesTakeThePlaceOfTheOnesOnScreen() = engine {
        addSubtitles(transcript, lines)
        val other = transcript.copy(url = "/c/other.vtt", label = "Other")
        addSubtitles(other, lines)
        val (one, two) = state.value.subtitleTracks
        selectSubtitle(one.id)
        assertEquals(listOf("One"), at(1_500))
        updateSubtitles(other, listOf(TranscriptCue(1_000, 3_000, "Dois")))
        assertEquals(listOf("One"), cues.value)
        updateSubtitles(transcript, listOf(TranscriptCue(1_000, 3_000, "Um")))
        assertEquals(listOf("Um"), cues.value)
        assertEquals(one.id, state.value.selectedSubtitle)
        selectSubtitle(two.id)
        assertEquals(listOf("Dois"), cues.value)
    }

    @Test fun theNextItemHasNoneOfThem() = engine {
        addSubtitles(transcript, lines)
        selectSubtitle(state.value.subtitleTracks.single().id)
        load(MediaSource("file:///other.mp3", StreamKind.PROGRESSIVE, title = "Next", startMillis = 1_500))
        assertEquals(emptyList(), state.value.subtitleTracks)
        assertNull(state.value.selectedSubtitle)
        assertEquals(emptyList(), cues.value)
        stop()
        addSubtitles(transcript, lines)
        assertEquals(emptyList(), state.value.subtitleTracks)
    }
}
