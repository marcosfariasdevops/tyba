package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SelectionTest {
    private val item = PlayItem("s", "1", ContentType.VIDEO, "T", "http://x/rss", creatorName = "C")
    private fun s(url: String, kind: StreamKind, h: Int? = null, br: Long? = null, lang: String? = null) = Stream(url, kind, height = h, bitrate = br, language = lang)
    private fun build(vararg st: Stream, q: Quality = DEFAULT_QUALITY, lang: String? = null, audioOnly: Boolean = false, live: Boolean = false, start: Long = 5) = buildSource(item, Streams(st.toList(), live = live), q, lang, audioOnly, start)

    @Test fun dashPreferredAndCapped() {
        val m = build(s("hls", StreamKind.HLS), s("dash", StreamKind.DASH))
        assertEquals("dash", m.url)
        assertEquals(1080, m.maxHeight)
        assertNull(build(s("dash", StreamKind.DASH), q = Quality.Auto).maxHeight)
    }

    @Test fun audioQualityCapsBitrateWithinLanguage() {
        val streams = Streams(
            listOf(
                s("v", StreamKind.VIDEO_ONLY, 720),
                s("en-160", StreamKind.AUDIO_ONLY, br = 160_000, lang = "en"),
                s("pt-48", StreamKind.AUDIO_ONLY, br = 48_000, lang = "pt"),
                s("pt-128", StreamKind.AUDIO_ONLY, br = 128_000, lang = "pt"),
                s("pt-160", StreamKind.AUDIO_ONLY, br = 160_000, lang = "pt"),
            ),
        )
        fun audio(q: AudioQuality) = buildSource(item, streams, DEFAULT_QUALITY, "pt", false, 0, audioQuality = q).audioUrl
        assertEquals("pt-160", audio(AudioQuality.HIGH))
        assertEquals("pt-128", audio(AudioQuality.MEDIUM))
        assertEquals("pt-48", audio(AudioQuality.LOW))
        val onlyBig = Streams(listOf(s("v", StreamKind.VIDEO_ONLY, 720), s("a1", StreamKind.AUDIO_ONLY, br = 256_000), s("a2", StreamKind.AUDIO_ONLY, br = 160_000)))
        assertEquals("a2", buildSource(item, onlyBig, DEFAULT_QUALITY, null, false, 0, audioQuality = AudioQuality.LOW).audioUrl)
        assertEquals(64_000, buildSource(item, Streams(listOf(s("d", StreamKind.DASH))), DEFAULT_QUALITY, null, false, 0, audioQuality = AudioQuality.LOW).maxAudioBitsPerSecond)
    }

    @Test fun videoOnlyGetsLanguageAudio() {
        val m = build(
            s("v", StreamKind.VIDEO_ONLY, 720),
            s("a-en", StreamKind.AUDIO_ONLY, br = 200, lang = "en"),
            s("a-pt", StreamKind.AUDIO_ONLY, br = 100, lang = "pt"),
            lang = "pt-BR",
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
            s("en", StreamKind.AUDIO_ONLY, br = 300, lang = "en"),
            s("pt-lo", StreamKind.AUDIO_ONLY, br = 64, lang = "pt"),
            s("pt-hi", StreamKind.AUDIO_ONLY, br = 128, lang = "pt"),
            s("v", StreamKind.PROGRESSIVE, 360),
            lang = "pt",
            audioOnly = true,
        )
        assertEquals("pt-hi", m.url)
        assertTrue(m.audioOnly)
        assertEquals(StreamKind.AUDIO_ONLY, m.kind)
    }

    @Test fun pickLanguage() {
        assertEquals("pt", pickAudioLanguage(listOf("en", "pt"), "pt-BR"))
        assertEquals("de", pickAudioLanguage(listOf("de", "en"), "fr"))
        assertNull(pickAudioLanguage(emptyList(), "fr"))
        assertEquals("en", pickAudioLanguage(listOf("pt", "en"), "fr", original = "en"))
        assertEquals("en", pickAudioLanguage(listOf("pt", "en"), "pt-BR", original = "en", saved = ORIGINAL_AUDIO))
        assertEquals("pt", pickAudioLanguage(listOf("pt", "en", "es"), "fr", original = "en", saved = "pt-BR"))
        // a pick saved with the code of the file it was made in
        assertEquals("pt", pickAudioLanguage(listOf("en", "pt"), "fr", original = "en", saved = "por"))
        assertEquals("en", pickAudioLanguage(listOf("pt", "en"), "fr", original = "en", saved = "ja"))
    }

    @Test fun originalAndLabels() {
        val st = Streams(
            listOf(
                Stream("a", StreamKind.AUDIO_ONLY, language = "pt", label = "Portuguese (dubbed)"),
                Stream("b", StreamKind.AUDIO_ONLY, language = "en", label = "English (original)", original = true),
            ),
        )
        assertEquals("en", originalAudioOf(st))
        assertEquals("English (original)", audioLabelsOf(st)["en"])
        assertEquals("pt", originalAudioOf(st.copy(streams = st.streams.map { it.copy(original = false) })))
    }

    @Test fun translation() {
        val st = Streams(
            emptyList(),
            subtitles = listOf(
                Subtitle("asr", "en", auto = true, translateUrl = "asr&tlang={lang}"),
                Subtitle("own", "de", translateUrl = "own&tlang={lang}"),
            ),
            translations = listOf("pt", "ja"),
        )
        val t = translatedSubtitle(st, "pt-BR", "Portuguese (auto-translated)")!!
        assertEquals("own&tlang=pt", t.url)
        assertEquals("pt", t.language)
        assertTrue(t.auto)
        assertNull(translatedSubtitle(st, "fr", null))
        assertNull(translatedSubtitle(st.copy(subtitles = listOf(Subtitle("x", "en"))), "pt", null))
        assertTrue(hasSubtitle(st, "de-DE"))
        assertEquals("en", spokenLanguage(st, null))
        assertEquals("pt", spokenLanguage(st, "pt"))
        assertNull(spokenLanguage(st.copy(subtitles = listOf(Subtitle("x", "en"))), null))
    }

    @Test fun choices() {
        val st = Streams(
            listOf(
                s("a", StreamKind.PROGRESSIVE, 480),
                s("b", StreamKind.VIDEO_ONLY, 720),
                s("c", StreamKind.VIDEO_ONLY, 480),
                s("d", StreamKind.AUDIO_ONLY, lang = "en"),
                s("e", StreamKind.HLS),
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
        val lib = testGraph()
        assertEquals(DEFAULT_QUALITY, lib.prefs.pref(QualityPref).first())
        for (q in listOf(Quality.Auto, Quality.Max(480))) {
            lib.prefs.set(QualityPref, q)
            assertEquals(q, lib.prefs.pref(QualityPref).first())
        }
        assertEquals(DEFAULT_QUALITY, decodeQuality("junk"))
        assertEquals(DEFAULT_QUALITY, decodeQuality(null))
    }
}
