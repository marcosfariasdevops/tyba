package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TorrentContentTest {
    private fun content(vararg paths: String, name: String? = null) = torrentContent(name, paths.map { TorrentFile(it, 1_000) })
    private fun TorrentContent.places() = entries.map { Triple(it.season, it.number, it.title) }

    @Test fun episodesComeInOrderWithTheirTitles() {
        val shown = content(
            "Harbor.Lights.S01.1080p/Harbor.Lights.S01E10.Low.Season.1080p.WEB.x264-GRP.mkv",
            "Harbor.Lights.S01.1080p/Harbor.Lights.S01E02.Salt.and.Rope.1080p.WEB.x264-GRP.mkv",
            "Harbor.Lights.S01.1080p/Harbor.Lights.S01E01.1080p.WEB.x264-GRP.mkv",
            "Harbor.Lights.S01.1080p/info.nfo",
            name = "Harbor.Lights.S01.1080p.WEB.x264-GRP",
        )
        assertEquals("Harbor Lights", shown.title)
        assertEquals(listOf(Triple(1, 1, null), Triple(1, 2, "Salt and Rope"), Triple(1, 10, "Low Season")), shown.places())
        assertEquals(listOf("Harbor.Lights.S01.1080p/info.nfo"), shown.others.map { it.path })
    }

    @Test fun theUsualWaysToNumberAreRead() {
        assertEquals(listOf(Triple(2, 3, "Tide")), content("Show 2x03 Tide.mp4").places())
        assertEquals(listOf(Triple(4, 7, null)), content("Show/Season 4/Episode 07.mkv").places())
        assertEquals(listOf(Triple(null, 5, null)), content("[Group] Show - 05 [1080p].mkv").places())
        assertEquals(listOf(Triple(null, 1, "Opening"), Triple(null, 2, "Night Bus")), content("Album/02 - Night Bus.flac", "Album/01. Opening.flac").places())
    }

    @Test fun aFilmIsNotAnEpisode() {
        val film = content("The.Long.Tide.2019.1080p.BluRay.x264.mkv", name = "The.Long.Tide.2019.1080p.BluRay.x264")
        assertEquals("The Long Tide (2019)", film.title)
        assertEquals(listOf(Triple(null, null, "The Long Tide (2019)")), film.places())
        assertEquals("2012 (2009)", torrentTitle("2012.2009.720p"))
        assertEquals("1917", torrentTitle("1917"))
        assertEquals("Movie", content("Movie.mkv").title)
    }

    @Test fun filesWithoutNumbersKeepAnOrderAPersonExpects() {
        assertEquals(listOf("part 2", "part 10"), content("x/part 10.mp3", "x/part 2.mp3").entries.map { it.title })
    }

    @Test fun videoComesBeforeAudioAndSamplesAreNotOffered() {
        val shown = content("x/theme.mp3", "x/film.mkv", "x/Sample/film-sample.mkv", "x/cover.jpg")
        assertEquals(listOf(TorrentKind.VIDEO, TorrentKind.AUDIO), shown.entries.map { it.kind })
        assertEquals(listOf("x/Sample/film-sample.mkv", "x/cover.jpg"), shown.others.map { it.path })
        assertEquals(1, content("sample.mkv").entries.size)
    }

    @Test fun subtitlesGoWithTheirVideo() {
        val shown = content("S/Show.S01E01.mkv", "S/Show.S01E02.mkv", "S/Show.S01E01.en.srt", "S/Show.S01E01.pt-BR.forced.srt", "S/Subs/Show.S01E02/2_Portuguese.srt", "S/other.srt")
        assertEquals(listOf("S/Show.S01E01.en.srt" to "en", "S/Show.S01E01.pt-BR.forced.srt" to "pt-BR"), shown.entries[0].subtitles.map { it.file.path to it.language })
        assertEquals(listOf("S/Subs/Show.S01E02/2_Portuguese.srt"), shown.entries[1].subtitles.map { it.file.path })
        assertEquals(listOf("S/other.srt"), shown.others.map { it.path })
        // why: with one video there is nothing to confuse a subtitle with
        assertEquals(1, content("Film/film.mkv", "Film/Subs/English.srt").entries.single().subtitles.size)
    }

    @Test fun namesFromStrangersAreCleaned() {
        val shown = content("../../etc/\u202Egpj.film\u0000\n.mkv", "a/..", "b/${"x".repeat(5_000)}.mp4")
        assertTrue(shown.entries.all { entry -> entry.title.orEmpty().let { it.length <= 200 && it.none { c -> c.isISOControl() || c == '\u202E' } } })
        assertEquals("gpj film", shown.entries.first { "gpj" in it.title.orEmpty() }.title)
        assertNull(cleanTorrentName(" \u200B\u0007 "))
        assertEquals("😀".repeat(100), cleanTorrentName("😀".repeat(500)))
    }

    @Test fun anEmptyTorrentHasNothingToShow() {
        val shown = content(name = "x")
        assertEquals(emptyList(), shown.entries)
        assertNull(content().title)
    }
}
