package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlin.test.Test
import kotlin.test.assertFalse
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

    private fun audio(n: NowPlaying, heights: List<Int> = emptyList(), before: Boolean = false) = showsAudioPage(n, EngineState(videoHeights = heights), before)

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
        assertFalse(audio(np(ContentType.VIDEO), before = true))
    }

    @Test fun thePictureIsOfferedOnlyWhereThereMayBeOne() {
        assertTrue(offersPicture(np(ContentType.MUSIC, audioOnly = true, streams = arrayOf(picture))))
        assertTrue(offersPicture(np(ContentType.PODCAST, audioOnly = true, streams = arrayOf(adaptive))))
        assertFalse(offersPicture(np(ContentType.PODCAST, audioOnly = true, streams = arrayOf(sound))))
        assertFalse(offersPicture(np(ContentType.MUSIC, audioOnly = true, streams = arrayOf(sound.copy(kind = StreamKind.AUDIO_ONLY)))))
        assertFalse(offersPicture(np(ContentType.PODCAST, streams = arrayOf(picture))), "it shows already")
    }
}
