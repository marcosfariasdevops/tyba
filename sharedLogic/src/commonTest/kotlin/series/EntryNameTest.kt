package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** #1637: what a file's name and the text under it say of the entry it is. */
class EntryNameTest {
    private fun read(file: String = "", text: String = "", comic: Boolean = false): String? = entryNameOf(file, text, comic)?.let { "${it.title}|${it.section ?: ""}|${it.number}${if (it.whole) "|whole" else ""}" }

    @Test fun namesOfEpisodes() {
        val names = mapOf(
            "The.Tidewatch.Tapes.S02E05.1080p.WEB-DL.x264-PIER.mkv" to "The Tidewatch Tapes|2|5.0",
            "The Tidewatch Tapes - S02E05 - Low water.mp4" to "The Tidewatch Tapes|2|5.0",
            "the_tidewatch_tapes_s2_e5_720p.mp4" to "the tidewatch tapes|2|5.0",
            "The Tidewatch Tapes (2021) S01E01E02.mkv" to "The Tidewatch Tapes|1|1.0",
            "Harbor Kitchen 2x05 [HDTV].avi" to "Harbor Kitchen|2|5.0",
            "Cozinha do Porto T02E05 Dublado.mp4" to "Cozinha do Porto|2|5.0",
            "Cozinha do Porto - Temporada 2 Episódio 5.mp4" to "Cozinha do Porto|2|5.0",
            "Cozinha do Porto 2ª Temporada Ep. 05.mp4" to "Cozinha do Porto|2|5.0",
            "Paper Moon Station Season 3 Episode 12 1080p.mkv" to "Paper Moon Station|3|12.0",
            "Paper Moon Station Episode 5.mp4" to "Paper Moon Station||5.0",
            "Paper Moon Station EP05 x265.mkv" to "Paper Moon Station||5.0",
            "[Lantern] Paper Moon Station - 12 [1080p][A1B2C3D4].mkv" to "Paper Moon Station||12.0",
            "[Lantern] Paper Moon Station - 12v2 (1920x1080 HEVC).mkv" to "Paper Moon Station||12.0",
            "Paper Moon Station - Episode 12.5.mkv" to "Paper Moon Station||12.5",
            "1899 S01E03.mkv" to "1899|1|3.0",
            "Route 66 S01E03.mkv" to "Route 66|1|3.0",
            "S02E05.mkv" to "|2|5.0",
            "05 Episodio 5.mp4" to "||5.0",
        )
        assertEquals(names, names.keys.associateWith { read(it) })
    }

    @Test fun textsUnderAnEpisode() {
        val texts = mapOf(
            "🎬 Cozinha do Porto\n📺 Temporada 2\n▶️ Episódio 5\n#serie #dublado" to "Cozinha do Porto|2|5.0",
            "#Paper_Moon_Station #S03E12" to "Paper Moon Station|3|12.0",
            "#PaperMoonStation #EP05" to "Paper Moon Station||5.0",
            "Série: Cozinha do Porto\nEpisódio: 07" to "Cozinha do Porto||7.0",
            "Episode 5 - Low water" to "||5.0",
        )
        assertEquals(texts, texts.keys.associateWith { read(text = it) })
    }

    @Test fun theFileAndTheTextFillInForEachOther() {
        assertEquals("The Tidewatch Tapes|2|5.0", read("The Tidewatch Tapes S02E05.mkv", "Tonight's episode 9!"))
        assertEquals("Cozinha do Porto|2|5.0", read("S02E05.mkv", "Cozinha do Porto\nTemporada 2 Episódio 5"))
        assertEquals("Cozinha do Porto|2|5.0", read("video_2024.mp4", "Cozinha do Porto T02E05"))
    }

    @Test fun namesOfNoEpisode() {
        val names = listOf(
            "The Lamp Keeper (2021) 1080p x264.mkv", "The.Lamp.Keeper.2021.2160p.WEB-DL.DDP5.1.H.265.mkv", "Harbor 1920x1080.mp4", "VID_20240312_101500.mp4",
            "First light, no wind", "Part 2 of my trip", "Top 10 boats of 2024", "Blade 2049.mkv", "10x zoom test.mp4", "16x9 crop.mp4", "MP4 test 5", "Step 3", "Ocean's 11.mkv",
            "Interview - 12", "IMG-0005.mp4", "Deep 5.mp4", "Recap 2.mp4", "", "S24 Ultra camera.mp4", "4x100 relay final.mp4", "Midnight EP 2024.mp4", "The best episode ever",
        )
        assertEquals(emptyMap(), names.associateWith { read(it) }.filterValues { it != null })
        assertEquals(emptyMap(), names.associateWith { read(text = it) }.filterValues { it != null })
    }

    @Test fun namesOfChapters() {
        val names = mapOf(
            "Salt on the Stairs - Chapter 12.cbz" to "Salt on the Stairs||12.0",
            "Salt on the Stairs Vol. 3 Ch. 12.5.cbz" to "Salt on the Stairs|3|12.5",
            "Salt on the Stairs v03 c012.cbz" to "Salt on the Stairs|3|12.0",
            "Sal na Escada - Capítulo 12.cbz" to "Sal na Escada||12.0",
            "Salt on the Stairs Volume 3.cbz" to "Salt on the Stairs||3.0|whole",
            "Salt on the Stairs 012 (2024) (Digital).cbz" to "Salt on the Stairs||12.0",
            "Salt on the Stairs v2 001 (2013).cbz" to "Salt on the Stairs|2|1.0",
            "Salt on the Stairs v03 012 (2024) (Digital).cbz" to "Salt on the Stairs|3|12.0",
            "Salt on the Stairs Vol. 3 #12.cbz" to "Salt on the Stairs|3|12.0",
            "Salt on the Stairs v03 (2024) (Digital).cbz" to "Salt on the Stairs||3.0|whole",
            "Salt on the Stairs #12.cbz" to "Salt on the Stairs||12.0",
        )
        assertEquals(names, names.keys.associateWith { read(it, comic = true) })
        assertNull(read("Salt on the Stairs 2024.cbz", comic = true))
        assertNull(read("Salt on the Stairs.cbz", comic = true))
        assertNull(read("Salt on the Stairs 012.mkv"), "a bare number names a chapter alone")
    }
}
