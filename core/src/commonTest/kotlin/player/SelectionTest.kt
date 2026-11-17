package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SelectionTest {
    private val item = PlayItem("s", "1", ContentType.VIDEO, "T", "http://x/rss", creatorName = "C")
    private fun s(url: String, kind: StreamKind, h: Int? = null, br: Long? = null, lang: String? = null) =
        Stream(url, kind, height = h, bitrate = br, language = lang)
    private fun build(vararg st: Stream, q: Quality = DEFAULT_QUALITY, lang: String? = null, audioOnly: Boolean = false, live: Boolean = false, start: Long = 5) =
        buildSource(item, Streams(st.toList(), live = live), q, lang, audioOnly, start)

    @Test fun dashPreferredAndCapped() {
        val m = build(s("hls", StreamKind.HLS), s("dash", StreamKind.DASH))
        assertEquals("dash", m.url)
        assertEquals(1080, m.maxHeight)
        assertNull(build(s("dash", StreamKind.DASH), q = Quality.Auto).maxHeight)
    }

    @Test fun videoOnlyGetsLanguageAudio() {
        val m = build(
            s("v", StreamKind.VIDEO_ONLY, 720), s("a-en", StreamKind.AUDIO_ONLY, br = 200, lang = "en"),
            s("a-pt", StreamKind.AUDIO_ONLY, br = 100, lang = "pt"), lang = "pt-BR",
        )
        assertEquals("v", m.url)
        assertEquals("a-pt", m.audioUrl)
    }

    @Test fun capPicksLowestWhenNoneFit() {
        val m = build(s("1080", StreamKind.PROGRESSIVE, 1080), s("720", StreamKind.PROGRESSIVE, 720), q = Quality.Max(480))
        assertEquals("720", m.url)
    }

    @Test fun progressiveWinsTie() {
        val m = build(s("vo", StreamKind.VIDEO_ONLY, 720), s("p", StreamKind.PROGRESSIVE, 720), s("a", StreamKind.AUDIO_ONLY))
        assertEquals("p", m.url)
        assertNull(m.audioUrl)
    }

    @Test fun audioOnlyPicksBestInLanguage() {
        val m = build(
            s("en", StreamKind.AUDIO_ONLY, br = 300, lang = "en"), s("pt-lo", StreamKind.AUDIO_ONLY, br = 64, lang = "pt"),
            s("pt-hi", StreamKind.AUDIO_ONLY, br = 128, lang = "pt"), s("v", StreamKind.PROGRESSIVE, 360),
            lang = "pt", audioOnly = true,
        )
        assertEquals("pt-hi", m.url)
        assertTrue(m.audioOnly)
        assertEquals(StreamKind.AUDIO_ONLY, m.kind)
    }

    @Test fun pickLanguage() {
        assertEquals("pt", pickAudioLanguage(listOf("en", "pt"), "pt-BR"))
        assertEquals("de", pickAudioLanguage(listOf("de", "en"), "fr"))
        assertNull(pickAudioLanguage(emptyList(), "fr"))
    }

    @Test fun choices() {
        val st = Streams(
            listOf(
                s("a", StreamKind.PROGRESSIVE, 480), s("b", StreamKind.VIDEO_ONLY, 720), s("c", StreamKind.VIDEO_ONLY, 480),
                s("d", StreamKind.AUDIO_ONLY, lang = "en"), s("e", StreamKind.HLS),
            ),
        )
        assertEquals(listOf(720, 480), heightsOf(st))
        assertEquals(listOf<String?>("en"), audioLanguagesOf(st))
        assertTrue(hasAdaptive(st))
    }

    @Test fun liveForcesStartZero() {
        assertEquals(0, build(s("p", StreamKind.PROGRESSIVE, 360), live = true).startMillis)
        assertEquals(5, build(s("p", StreamKind.PROGRESSIVE, 360)).startMillis)
    }

    @Test fun emptyThrows() {
        assertFailsWith<IllegalArgumentException> { build() }
    }

    @Test fun podcast() {
        assertEquals("http://x/rss", buildSource(item, podcastStreams(item), Quality.Auto, null, false, 0).url)
    }

    @Test fun qualitySetting() = runTest {
        val lib = testLibrary()
        assertEquals(DEFAULT_QUALITY, lib.defaultQuality().first())
        for (q in listOf(Quality.Auto, Quality.Max(480))) {
            lib.setDefaultQuality(q)
            assertEquals(q, lib.defaultQuality().first())
        }
        assertEquals(DEFAULT_QUALITY, decodeQuality("junk"))
        assertEquals(DEFAULT_QUALITY, decodeQuality(null))
    }
}
