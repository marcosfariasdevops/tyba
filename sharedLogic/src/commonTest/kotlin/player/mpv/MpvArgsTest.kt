package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MpvArgsTest {
    @Test fun edlKeepsSeparatorsInUrls() {
        val v = "https://h/v?a=1;b,2"
        assertEquals("edl://!new_stream;!no_clip;!no_chapters;%${v.length}%$v;!new_stream;!no_clip;!no_chapters;%9%https://a", edlOf(v, "https://a"))
    }

    @Test fun headersSplitUserAgent() {
        val (ua, rest) = headerArgs(mapOf("user-agent" to "UA", "Referer" to "r"))
        assertEquals("UA", ua)
        assertEquals(listOf("Referer: r"), rest)
        assertNull(headerArgs(mapOf("X" to "y")).first)
    }

    @Test fun parsesTracks() {
        val m = mapOf(
            "track-list/count" to "2",
            "track-list/0/id" to "1",
            "track-list/0/type" to "video",
            "track-list/0/demux-h" to "720",
            "track-list/1/id" to "2",
            "track-list/1/type" to "sub",
            "track-list/1/lang" to "en",
            "track-list/1/external-filename" to "u",
        )
        assertEquals(
            listOf(MpvTrack("1", "video", null, null, 720, null), MpvTrack("2", "sub", "en", null, null, "u")),
            parseTracks { m[it] },
        )
        assertEquals(emptyList(), parseTracks { null })
    }

    @Test fun readsThreeLetterLanguagesAsTheirTwoLetterCode() {
        fun read(lang: String) = parseTracks { mapOf("track-list/count" to "1", "track-list/0/id" to "1", "track-list/0/type" to "sub", "track-list/0/lang" to lang)[it] }.single().lang
        assertEquals(listOf("pt", "en", "ja"), listOf("por", "eng", "JPN").map(::read))
        // the bibliographic codes, which Matroska files use, next to the terminological ones
        assertEquals(listOf("de", "de", "fr", "fr", "zh", "cs", "mi"), listOf("ger", "deu", "fre", "fra", "chi", "cze", "mao").map(::read))
        // the current codes, not the withdrawn ones Java lists beside them
        assertEquals(listOf("he", "id", "yi"), listOf("heb", "ind", "yid").map(::read))
        assertEquals(listOf("pt-BR", "zh_TW"), listOf("por-BR", "zho_TW").map(::read))
        // a two-letter code, a language without one and an unknown language stay as they came
        assertEquals(listOf("pt-BR", "fil", "und"), listOf("pt-BR", "fil", "und").map(::read))
    }

    @Test fun readsHlsVariants() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=1,BANDWIDTH=2149280,CODECS="avc1.64001f",RESOLUTION=1280x720
            v720.m3u8
            #EXT-X-I-FRAME-STREAM-INF:BANDWIDTH=9,RESOLUTION=1280x720,URI="i.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=64000,CODECS="mp4a.40.2"
            audio.m3u8
        """.trimIndent()
        assertEquals(listOf(HlsVariant(2149280, 720), HlsVariant(64000, null)), hlsVariantsOf(master))
        assertEquals(emptyList(), hlsVariantsOf("#EXTM3U\n#EXTINF:5.0,\nseg.ts"))
    }

    @Test fun hlsRateOpensTheTallestVariantUnderTheCap() {
        // a taller VP9 variant with a lower bandwidth than the AVC ones, as on YouTube
        val v = listOf(HlsVariant(839_101, 1440), HlsVariant(4_000_000, 1080), HlsVariant(2_500_000, 1080), HlsVariant(1_500_000, 720))
        assertEquals("4000000", hlsRateOf(v, 1080))
        assertEquals("839101", hlsRateOf(v, null))
        assertEquals("839101", hlsRateOf(v, 2160))
        assertEquals("1500000", hlsRateOf(v, 360))
        assertEquals("max", hlsRateOf(listOf(HlsVariant(64_000, null)), 720))
        assertEquals("max", hlsRateOf(emptyList(), 720))
    }

    @Test fun picksVideoTrack() {
        val t = listOf(360, 720, 1080).map { MpvTrack("$it", "video", null, null, it, null) } + MpvTrack("a", "audio", null, null, null, null)
        assertEquals("720", pickVideoTrack(t, 720))
        assertEquals("360", pickVideoTrack(t, 240))
        assertEquals("1080", pickVideoTrack(t, null))
        assertNull(pickVideoTrack(t.takeLast(1), null))
    }

    @Test fun picksAudioTrackUnderBitrateCap() {
        fun a(id: String, lang: String?, bps: Long?) = MpvTrack(id, "audio", lang, null, null, null, bps)
        val t = listOf(a("en", "en", 160_000), a("pt48", "pt", 48_000), a("pt128", "pt", 128_000), a("pt160", "pt-BR", 160_000))
        assertEquals("pt128", pickAudioTrack(t, "pt", 128_000))
        assertEquals("pt48", pickAudioTrack(t, "pt", 32_000))
        assertEquals("pt160", pickAudioTrack(t, "pt", null))
        assertNull(pickAudioTrack(listOf(a("x", "en", 160_000), a("y", "en", null)), "en", 64_000))
    }

    @Test fun quotesEscape() {
        assertEquals("\"a\\\"b\\\\c\"", quoted("a\"b\\c"))
    }

    @Test fun aReferenceResolvesAgainstItsPlaylist() {
        val base = "https://h:8443/a/b/list.m3u8?sig=x/y#top"
        assertEquals("https://h:8443/a/b/seg.ts", resolveUrl(base, "seg.ts"))
        assertEquals("https://h:8443/a/b/seg.ts?t=1/../2", resolveUrl(base, "./seg.ts?t=1/../2"))
        assertEquals("https://h:8443/a/seg.ts", resolveUrl(base, "../seg.ts"))
        assertEquals("https://h:8443/seg.ts", resolveUrl(base, "../../../seg.ts"))
        assertEquals("https://h:8443/a/", resolveUrl(base, ".."))
        assertEquals("https://h:8443/", resolveUrl(base, "../.."))
        assertEquals("https://h:8443/a/b/", resolveUrl(base, "."))
        assertEquals("https://h:8443/x/y.ts", resolveUrl(base, "/x/y.ts"))
        assertEquals("https://h:8443/a/b/list.m3u8?q", resolveUrl(base, "?q"))
        assertEquals("https://other/x", resolveUrl(base, "//other/x"))
        assertEquals("https://h/seg.ts", resolveUrl("https://h", "seg.ts"))
    }

    @Test fun anAbsoluteReferenceKeepsEveryByte() {
        val signed = "https://m/a/../b%2Cc?x=%7E&sig=A%3D/./"
        assertEquals(signed, resolveUrl("https://h/list.m3u8", signed))
        assertEquals("file:///etc/passwd", resolveUrl("https://h/list.m3u8", "file:///etc/passwd"))
        assertEquals("seg.ts", resolveUrl("list.m3u8", "seg.ts"))
    }

    @Test fun audioFilterChain() {
        assertEquals("", audioFilters(false, false, false))
        assertEquals("", audioFilters(true, false, true))
        assertEquals("lavfi=[silenceremove=stop_periods=-1:stop_duration=0.5:stop_threshold=-45dB]", audioFilters(true, false, false))
        assertEquals("lavfi=[dynaudnorm=f=250:g=15]", audioFilters(true, true, true))
        assertEquals(
            "lavfi=[silenceremove=stop_periods=-1:stop_duration=0.5:stop_threshold=-45dB,dynaudnorm=f=250:g=15]",
            audioFilters(true, true, false),
        )
    }
}
