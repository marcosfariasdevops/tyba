package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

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
        assertEquals("Ocean's 11 (2001)", torrentTitle("Ocean's.11.2001.1080p"))
        assertEquals("A Complete Unknown (2024)", torrentTitle("A.Complete.Unknown.2024.1080p"))
        assertEquals("Harbor Lights", torrentTitle("Harbor.Lights.Complete.Series.1080p"))
        assertEquals("Blade Runner 2049 (2017)", torrentTitle("Blade.Runner.2049.2017.1080p"))
    }

    @Test fun filesWithoutNumbersKeepAnOrderAPersonExpects() {
        assertEquals(listOf("part 2", "part 10"), content("x/part 10.mp3", "x/part 2.mp3").entries.map { it.title })
    }

    @Test fun namesInAnyScriptHaveOneOrder() {
        // A digit of another script is text: read as a number by its length, these three would go round in a circle
        val names = listOf("1\u096F", "1\u0660aa", "1\u0905")
        val sorted = names.sorted().map { "x/$it.mp3" }
        for (order in listOf(names, names.reversed(), names.drop(1) + names.first())) {
            assertEquals(sorted, torrentContent(null, order.map { TorrentFile("x/$it.mp3", 1) }).entries.map { it.file.path })
        }
    }

    @Test fun thousandsOfFilesAreSortedOutInTime() {
        val videos = (1..3_000).map { "S/Show.$it.end.mkv" }
        val subtitles = (1..3_000).flatMap { n -> listOf("en", "pt", "zh").map { "S/Show.$n.end.$it.srt" } }
        val taken = measureTime { assertTrue(torrentContent(null, (videos + subtitles).map { TorrentFile(it, 1) }).entries.all { it.subtitles.size == 3 }) }
        assertTrue(taken < 20.seconds, "took $taken")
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
        // No tag, or the one of an unknown language, is no language: a pick kept as "und" would match any such track of the next episode
        assertEquals("" to "2 Portuguese", shown.entries[1].subtitles.single().at("/x/2.srt".toPath()).let { it.language to it.label?.replace('_', ' ') })
        assertNull(content("film.mkv", "film.und.srt").entries.single().subtitles.single().language)
        // The same name in two seasons: the one in the subtitle's folder
        val seasons = content("S1/01.mkv", "S2/01.mkv", "S2/01.en.srt")
        assertEquals(listOf("S2/01.mkv"), seasons.entries.filter { it.subtitles.isNotEmpty() }.map { it.file.path })
        // Two videos of one name: the first in the list
        val twins = content("film.mkv", "film.mp4", "film.srt")
        assertEquals(listOf("film.mkv"), twins.entries.filter { it.subtitles.isNotEmpty() }.map { it.file.path })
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
