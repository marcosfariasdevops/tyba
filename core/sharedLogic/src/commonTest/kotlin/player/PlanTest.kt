package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.extensionapi.PartsKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.LocalMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PlanTest {
    private val item = PlayItem("s", "v", ContentType.VIDEO, "T", "https://e/v")
    private val music = item.copy(type = ContentType.MUSIC)
    private fun prefs(
        audioOnly: Boolean = false,
        musicAudioOnly: Boolean = false,
        saved: String? = null,
        captions: String? = null,
        last: String = "",
        speed: Float = 2f,
        quality: Quality = DEFAULT_QUALITY,
    ) = PlaybackPrefs(quality, AudioQuality.HIGH, saved, audioOnly, musicAudioOnly, captions, last, speed)

    private val audio = listOf(
        Stream("https://e/v.mp4", StreamKind.VIDEO_ONLY, height = 720),
        Stream("https://e/pt.m4a", StreamKind.AUDIO_ONLY, language = "pt"),
        Stream("https://e/en.m4a", StreamKind.AUDIO_ONLY, language = "en", original = true),
    )
    private val streams = Streams(audio)
    private fun resolved(s: Streams = streams, local: LocalMedia? = null, detail: Detail? = null) = ResolvedMedia(detail, s, null, local)
    private fun go(p: PlaybackPrefs, sys: String = "pt", s: Streams = streams, i: PlayItem = item, r: ResolvedMedia = resolved(s), start: Long = 5_000) = plan(i, r, p, sys, start)

    @Test fun audioOnlyPref() {
        assertEquals(false, go(prefs()).audioOnly)
        assertEquals(true, go(prefs(audioOnly = true)).audioOnly)
    }

    @Test fun musicAudioOnly() {
        assertEquals(true, go(prefs(musicAudioOnly = true), i = music).audioOnly)
        assertEquals(false, go(prefs(musicAudioOnly = true)).audioOnly)
        assertEquals(false, go(prefs(), i = music).audioOnly)
        val byCategory = Detail(Item("v", ContentType.VIDEO, "T", "u"), category = "Music")
        assertEquals(true, go(prefs(musicAudioOnly = true), r = resolved(detail = byCategory)).audioOnly)
    }

    @Test fun localAudioOnlyDownload() {
        val local = LocalMedia("/f.m4a", true, null, emptyList())
        assertEquals(true, go(prefs(), r = resolved(Streams(listOf(Stream("/f.m4a", StreamKind.PROGRESSIVE))), local)).audioOnly)
    }

    @Test fun anItemsSeriesIsItsEntrysOrItselfWhenItsPartsAreEpisodes() {
        val episode = item.copy(entry = EntryRef("sr", "Show"))
        assertEquals(SeriesKey("s", "sr"), seriesKey(episode, null))
        assertNull(seriesKey(item, null))
        val parts = Detail(Item("v", ContentType.VIDEO, "T", "u"), parts = listOf(Part("p1", "A"), Part("p2", "B")), partsKind = PartsKind.EPISODES)
        assertEquals(SeriesKey("s", "v"), seriesKey(item, parts))
        assertNull(seriesKey(item, parts.copy(partsKind = PartsKind.PARTS)))
        val named = Detail(Item("v", ContentType.VIDEO, "T", "u", entry = EntryRef("sr2", "Show")))
        assertEquals(SeriesKey("s", "sr2"), seriesKey(item, named))
    }

    @Test fun theSeriesCaptionsWinOverTheCaptionsSetting() {
        val own = prefs(captions = "pt", last = "fr").copy(seriesSubtitles = "ja")
        assertEquals("ja", go(own).subtitleLanguage)
        assertEquals("", go(own.copy(seriesSubtitles = "")).subtitleLanguage)
    }

    @Test fun savedAudio() {
        assertEquals("en", go(prefs(saved = ORIGINAL_AUDIO), sys = "pt").audioLanguage)
        assertEquals("en", go(prefs(saved = "en"), sys = "pt").audioLanguage)
        assertEquals("pt", go(prefs(saved = "ja"), sys = "pt").audioLanguage) // absent: system
        assertEquals("en", go(prefs(saved = "ja"), sys = "de").audioLanguage) // then original
    }

    @Test fun theCaptionLanguagesWantedStartWithThePick() {
        val read = listOf("de", "en")
        assertEquals(listOf("fr", "de", "en"), captionLanguages(prefs(last = "fr"), "pt-BR", read))
        assertEquals(listOf("es", "de", "en"), captionLanguages(prefs(captions = "es", last = "fr"), "pt-BR", read))
        assertEquals(listOf("pt-BR", "de", "en"), captionLanguages(prefs(captions = APP_LANGUAGE), "pt-BR", read))
        assertEquals(listOf("it", "de", "en"), captionLanguages(prefs(captions = "es").copy(seriesSubtitles = "it"), "pt-BR", read))
        // why: captions off are "", which no track is in
        assertEquals(read, captionLanguages(prefs(), "pt-BR", read))
    }

    @Test fun captionsUnsetCarriesLast() {
        assertEquals("fr", go(prefs(last = "fr")).subtitleLanguage)
        assertEquals("", go(prefs()).subtitleLanguage)
    }

    @Test fun theSeriesAudioIsAskedForWhenTheTracksAreInsideTheFile() {
        val file = Streams(listOf(Stream("https://e/v.m3u8", StreamKind.HLS)))
        assertEquals("ja", go(prefs(saved = "ja").copy(seriesAudio = "ja"), s = file).source.audioLanguage)
        // the original and a pick made outside the series name no track of this file
        assertNull(go(prefs(saved = ORIGINAL_AUDIO).copy(seriesAudio = ORIGINAL_AUDIO), s = file).source.audioLanguage)
        assertNull(go(prefs(saved = "ja"), s = file).source.audioLanguage)
        // the file may not have it, so the captions go by what is known to be spoken
        val dubbed = file.copy(subtitles = listOf(Subtitle("https://e/ja.vtt", "ja", auto = true)))
        assertEquals("pt", go(prefs(captions = "pt", saved = "pt").copy(seriesAudio = "pt"), s = dubbed).subtitleLanguage)
        // listed tracks tell what there is
        assertEquals("pt", go(prefs(saved = "ja").copy(seriesAudio = "ja")).source.audioLanguage)
    }

    @Test fun captionsAppLanguage() {
        // spoken en (original, saved), system pt: captions on in pt
        assertEquals("pt", go(prefs(captions = APP_LANGUAGE, saved = "en"), sys = "pt").subtitleLanguage)
        // spoken equals the system's: off
        assertEquals("", go(prefs(captions = APP_LANGUAGE), sys = "pt").subtitleLanguage)
        // unknown spoken language: off
        assertEquals("", go(prefs(captions = APP_LANGUAGE), sys = "pt", s = Streams(listOf(audio[0]))).subtitleLanguage)
        assertEquals("ja", go(prefs(captions = "ja", saved = "en")).subtitleLanguage)
    }

    @Test fun translationIsLastAndUnprepared() {
        val s = streams.copy(subtitles = listOf(Subtitle("https://e/en.vtt", "en", translateUrl = "https://e/t?l={lang}")), translations = listOf("ja"))
        val p = plan(item, resolved(s), prefs(last = "ja"), "pt", 0) { "T-$it" }
        val t = assertNotNull(p.translation)
        assertEquals("ja", t.language)
        assertEquals("T-ja", t.label)
        assertEquals(t, p.source.subtitles.last())
        assertEquals(2, p.source.subtitles.size)
        // an own track in that language: no translation
        assertNull(plan(item, resolved(s), prefs(last = "en"), "pt", 0).translation)
    }

    @Test fun liveIsOneTimesFromStart() {
        val p = go(prefs(), s = streams.copy(live = true))
        assertEquals(true, p.live)
        assertEquals(1f, p.speed)
        assertEquals(0L, p.source.startMillis)
        val v = go(prefs())
        assertEquals(2f, v.speed)
        assertEquals(5_000L, v.source.startMillis)
    }

    @Test fun qualityCapPicksStream() {
        val s = Streams(listOf(Stream("https://e/1080", StreamKind.PROGRESSIVE, height = 1080), Stream("https://e/480", StreamKind.PROGRESSIVE, height = 480)))
        assertEquals("https://e/480", go(prefs(quality = Quality.Max(720)), s = s).source.url)
        assertEquals("https://e/1080", go(prefs(), s = s).source.url)
    }

    @Test fun partTitle() {
        val d = Detail(Item("v", ContentType.VIDEO, "T", "u"), parts = listOf(io.gitlab.marcosfariasdev.tyba.extensionapi.Part("a", "A"), io.gitlab.marcosfariasdev.tyba.extensionapi.Part("b", "B")))
        assertEquals("T · B", go(prefs(), r = ResolvedMedia(d, streams, 1, null)).source.title)
    }
}
