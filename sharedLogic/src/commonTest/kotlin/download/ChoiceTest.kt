package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import kotlin.test.Test
import kotlin.test.assertEquals

class ChoiceTest {
    private fun prog(h: Int?) = Stream("p$h", StreamKind.PROGRESSIVE, height = h)
    private fun vid(h: Int) = Stream("v$h", StreamKind.VIDEO_ONLY, height = h)
    private fun aud(lang: String? = null, br: Long? = null) = Stream("a$lang$br", StreamKind.AUDIO_ONLY, language = lang, bitrate = br)
    private val dash = Stream("d", StreamKind.DASH)
    private val hls = Stream("h", StreamKind.HLS)

    private fun choose(
        vararg s: Stream,
        cap: Int? = null,
        audioOnly: Boolean = false,
        lang: String? = null,
        manifests: Boolean = false,
        live: Boolean = false,
        type: ContentType = ContentType.VIDEO,
    ) = chooseDownload(Streams(s.toList(), live = live), type, cap, audioOnly, lang, manifests)

    @Test fun separateBeatsProgressiveUnderCap() {
        val a = aud()
        assertEquals(DownloadChoice.Separate(vid(1080), a), choose(prog(720), vid(1080), a, cap = 1080))
        assertEquals(DownloadChoice.Single(prog(720)), choose(prog(720), vid(1080), a, cap = 720))
        assertEquals(DownloadChoice.Separate(vid(1080), a), choose(prog(720), vid(1080), a))
    }

    @Test fun tieGoesToProgressive() {
        assertEquals(DownloadChoice.Single(prog(720)), choose(prog(720), vid(720), aud()))
    }

    @Test fun nothingUnderCapTakesLowest() {
        assertEquals(DownloadChoice.Single(prog(1080)), choose(prog(1440), prog(1080), cap = 480))
    }

    @Test fun videoOnlyWithoutAudioIsUnavailable() {
        assertEquals(DownloadChoice.Unavailable, choose(vid(720)))
    }

    @Test fun manifests() {
        assertEquals(DownloadChoice.Manifest(dash, 720), choose(dash, cap = 720, manifests = true))
        assertEquals(DownloadChoice.Unavailable, choose(dash, cap = 720))
        assertEquals(DownloadChoice.Manifest(dash, null), choose(hls, dash, manifests = true))
    }

    @Test fun liveIsUnavailable() {
        assertEquals(DownloadChoice.Unavailable, choose(prog(720), live = true))
        assertEquals(DownloadChoice.Unavailable, choose(prog(720), type = ContentType.LIVE))
    }

    @Test fun audioOnly() {
        val en = aud("en", 128)
        val de = aud("de", 64)
        assertEquals(DownloadChoice.Single(de), choose(en, de, audioOnly = true, lang = "de"))
        assertEquals(DownloadChoice.Single(en), choose(en, de, audioOnly = true))
        assertEquals(DownloadChoice.Single(prog(null)), choose(prog(null), audioOnly = true))
    }

    @Test fun extensions() {
        assertEquals("mp4", fileExtension(Stream("u", StreamKind.PROGRESSIVE, mimeType = "video/mp4; codecs=avc1")))
        assertEquals("webm", fileExtension(Stream("u", StreamKind.AUDIO_ONLY, mimeType = "audio/webm")))
        assertEquals("mp3", fileExtension(Stream("https://x/a.MP3?x=1", StreamKind.PROGRESSIVE)))
        assertEquals("m4a", fileExtension(Stream("https://x/a", StreamKind.AUDIO_ONLY)))
    }

    private val enAuto = Subtitle("1", "en", auto = true)
    private val en = Subtitle("2", "en")
    private val enSdh = Subtitle("3", "en-US", label = "SDH")
    private val de = Subtitle("4", "de")
    private val frAuto = Subtitle("5", "fr", auto = true)
    private val ja = Subtitle("6", "ja")
    private val all = listOf(enAuto, en, enSdh, de, frAuto, ja)

    private fun picked(keep: SubtitleKeep, languages: List<String> = emptyList(), original: String? = null, subtitles: List<Subtitle> = all) =
        pickSubtitles(subtitles, SubtitleChoice(keep, languages, original))

    @Test fun mySubtitlesAreThoseOfMyLanguagesAndOfTheOriginal() {
        assertEquals(listOf(de, ja), picked(SubtitleKeep.MINE, listOf("de"), "ja"))
        assertEquals(listOf(en, enSdh, de), picked(SubtitleKeep.MINE, listOf("en-GB", "de"), "en"))
    }

    @Test fun anAutomaticSubtitleIsKeptOnlyWhereNoPersonMadeOne() {
        assertEquals(listOf(en, enSdh), picked(SubtitleKeep.MINE, listOf("en"), "en"))
        assertEquals(listOf(frAuto, de), picked(SubtitleKeep.MINE, listOf("fr"), "de"))
    }

    @Test fun anUnknownOriginalIsTheFirstListedByAPerson() = assertEquals(listOf(de, en, enSdh), picked(SubtitleKeep.MINE, listOf("de")))

    @Test fun allKeepsEverySubtitle() = assertEquals(all, picked(SubtitleKeep.ALL))

    @Test fun chosenKeepsThePickedLanguagesAlone() = assertEquals(listOf(frAuto, de), picked(SubtitleKeep.CHOSEN, listOf("fr", "de"), "ja"))

    @Test fun chosenKeepsTheOriginalWhenNoPickedLanguageIsThere() = assertEquals(listOf(ja), picked(SubtitleKeep.CHOSEN, listOf("ko"), "ja"))

    @Test fun nothingListedKeepsNothing() = SubtitleKeep.entries.forEach { assertEquals(emptyList(), picked(it, listOf("en"), subtitles = emptyList())) }
}
