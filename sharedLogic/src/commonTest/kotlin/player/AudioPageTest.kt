package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AudioPageTest {
    private val sound = Stream("https://x/1.mp3", StreamKind.PROGRESSIVE)
    private val picture = Stream("https://x/1", StreamKind.PROGRESSIVE, height = 720)
    private val adaptive = Stream("https://x/1.m3u8", StreamKind.HLS)

    private fun np(type: ContentType, audioOnly: Boolean = false, category: String? = null, vararg streams: Stream) = NowPlaying(
        PlayItem("s", "1", type, "T", "https://x/1"),
        audioOnly = audioOnly,
        detail = category?.let { Detail(Item("1", ContentType.VIDEO, "T", "https://x/1"), category = it) },
        streams = streams.takeIf { it.isNotEmpty() }?.let { Streams(it.toList()) },
    )

    private fun audio(n: NowPlaying, heights: List<Int> = emptyList(), before: Boolean? = null, started: Boolean = false) = showsAudioPage(n, EngineState(videoHeights = heights, started = started), before)

    @Test fun soundOnlyPlaysOnTheAudioPage() {
        assertTrue(audio(np(ContentType.MUSIC, audioOnly = true, streams = arrayOf(picture))))
        assertTrue(audio(np(ContentType.VIDEO, audioOnly = true, category = "music", streams = arrayOf(picture))))
        assertTrue(audio(np(ContentType.PODCAST, audioOnly = true, streams = arrayOf(picture))))
        assertTrue(audio(np(ContentType.AUDIOBOOK, audioOnly = true, streams = arrayOf(picture))))
    }

    @Test fun aSourceWithNoPicturePlaysOnTheAudioPage() {
        assertTrue(audio(np(ContentType.PODCAST, streams = arrayOf(sound))))
        assertTrue(audio(np(ContentType.AUDIOBOOK, streams = arrayOf(sound))))
        assertTrue(audio(np(ContentType.MUSIC, streams = arrayOf(sound.copy(kind = StreamKind.AUDIO_ONLY)))))
    }

    /** An engine lists a sound file's embedded cover among its pictures. */
    @Test fun aCoverInsideASoundFileIsNoPicture() = assertTrue(audio(np(ContentType.PODCAST, streams = arrayOf(sound)), heights = listOf(1400)))

    @Test fun aPictureKeepsTheVideoPage() {
        assertFalse(audio(np(ContentType.MUSIC, streams = arrayOf(picture))))
        assertFalse(audio(np(ContentType.PODCAST, streams = arrayOf(picture))))
        assertFalse(audio(np(ContentType.PODCAST, streams = arrayOf(sound.copy(url = "https://x/show.MP4?token=1")))))
        assertFalse(audio(np(ContentType.PODCAST, streams = arrayOf(sound.copy(mimeType = "video/mp4")))))
        assertFalse(audio(np(ContentType.PODCAST, streams = arrayOf(adaptive)), heights = listOf(720)))
        assertTrue(audio(np(ContentType.PODCAST, streams = arrayOf(adaptive))))
    }

    @Test fun aVideoKeepsTheVideoPageWithItsSoundAlone() {
        assertFalse(audio(np(ContentType.VIDEO, audioOnly = true, category = "Gaming", streams = arrayOf(picture))))
        assertFalse(audio(np(ContentType.LIVE, audioOnly = true, streams = arrayOf(adaptive))))
    }

    @Test fun whatIsStillLoadingKeepsThePageItIsExpectedOn() {
        assertTrue(audio(np(ContentType.PODCAST)))
        assertTrue(audio(np(ContentType.AUDIOBOOK)))
        assertTrue(audio(np(ContentType.MUSIC), before = true), "the next track of an album")
        assertFalse(audio(np(ContentType.MUSIC)))
        assertFalse(audio(np(ContentType.PODCAST), before = false), "a video podcast that reloads")
        assertFalse(audio(np(ContentType.VIDEO), before = true))
    }

    @Test fun anAdaptiveStreamKeepsThePageUntilTheEngineKnowsItsPictures() {
        val show = np(ContentType.PODCAST, streams = arrayOf(adaptive))
        assertFalse(audio(show, before = false), "the picture's surface stays while the playlist is read")
        assertTrue(audio(show, before = true))
        assertTrue(audio(show, before = false, started = true), "it plays and has no picture")
        assertFalse(audio(show, heights = listOf(720), before = true, started = true))
    }

    private fun captioned(vararg tracks: Subtitle, type: ContentType = ContentType.PODCAST) = np(type, streams = arrayOf(sound)).let { n -> n.copy(streams = n.streams?.copy(subtitles = tracks.toList())) }

    @Test fun captionsStandInForAMissingTranscript() {
        val heard = Subtitle("https://x/en-auto.vtt", "en", auto = true)
        val english = Subtitle("https://x/en.vtt", "en")
        val portuguese = Subtitle("https://x/pt.vtt", "pt-BR")
        assertEquals(portuguese, captionsToRead(captioned(heard, english, portuguese), "pt"))
        assertEquals(english, captionsToRead(captioned(heard, english, portuguese), ""), "a source's own come before speech-recognised ones")
        assertEquals(portuguese, captionsToRead(captioned(english, portuguese).copy(audioLanguage = "pt"), ""), "the language spoken")
        assertEquals(heard, captionsToRead(captioned(heard), "ja"))
        assertNull(captionsToRead(captioned(), "en"))
        assertNull(captionsToRead(captioned(english).copy(transcript = listOf(TranscriptCue(0, 1, "Hi"))), "en"), "its own transcript is there")
        assertNull(captionsToRead(captioned(english, type = ContentType.MUSIC), "en"), "a song has no transcript")
    }

    @Test fun thePictureIsOfferedOnlyWhereThereMayBeOne() {
        assertTrue(offersPicture(np(ContentType.MUSIC, audioOnly = true, streams = arrayOf(picture))))
        assertTrue(offersPicture(np(ContentType.PODCAST, audioOnly = true, streams = arrayOf(adaptive))))
        assertFalse(offersPicture(np(ContentType.PODCAST, audioOnly = true, streams = arrayOf(sound))))
        assertFalse(offersPicture(np(ContentType.MUSIC, audioOnly = true, streams = arrayOf(sound.copy(kind = StreamKind.AUDIO_ONLY)))))
        assertFalse(offersPicture(np(ContentType.PODCAST, streams = arrayOf(picture))), "it shows already")
    }

    @Test fun aSourceMayHaveAPictureWhateverThePlayerShows() {
        assertTrue(hasPicture(np(ContentType.VIDEO)))
        assertTrue(hasPicture(np(ContentType.MUSIC, streams = arrayOf(picture))))
        assertTrue(hasPicture(np(ContentType.PODCAST, streams = arrayOf(picture))))
        assertFalse(hasPicture(np(ContentType.MUSIC)))
        assertFalse(hasPicture(np(ContentType.PODCAST)))
        assertFalse(hasPicture(np(ContentType.PODCAST, streams = arrayOf(sound))))
    }
}
