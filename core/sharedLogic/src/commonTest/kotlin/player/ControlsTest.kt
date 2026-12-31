package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ControlsTest {
    private val item = PlayItem(RSS_SOURCE, "a", ContentType.VIDEO, "T", "https://x/a")
    private val np = NowPlaying(item, loading = false)
    private val s = EngineState()

    private fun audio(lang: String, label: String? = null, original: Boolean = false) = Stream("https://x/$lang", StreamKind.AUDIO_ONLY, language = lang, label = label, original = original)

    @Test fun liveAndAudioOnlyGateMenus() {
        val vod = controlState(np, s)
        assertTrue(vod.speedMenu)
        assertTrue(vod.loopMenu)
        assertTrue(vod.qualityMenu)
        for (c in listOf(controlState(np.copy(live = true), s), controlState(np, s.copy(live = true)))) {
            assertTrue(c.live)
            assertFalse(c.speedMenu)
            assertFalse(c.loopMenu)
        }
        assertFalse(controlState(np.copy(audioOnly = true), s).qualityMenu)
    }

    @Test fun qualityCap() {
        val heights = s.copy(videoHeights = listOf(720, 360))
        assertNull(controlState(np.copy(quality = Quality.Auto), heights).qualityHeight)
        assertEquals(720, controlState(np.copy(quality = Quality.Max(1080)), heights).qualityHeight)
        assertEquals(240, controlState(np.copy(quality = Quality.Max(240)), heights).qualityHeight)
        assertEquals(listOf(720, 360), controlState(np, heights).qualityHeights)
    }

    @Test fun audioChoices() {
        val streams = Streams(listOf(audio("pt", "Portuguese (dubbed)"), audio("en", null, original = true)))
        val c = controlState(np.copy(streams = streams), s)
        assertEquals(
            listOf(AudioChoice("pt", "pt", "Portuguese (dubbed)", false), AudioChoice("en", "en", null, true)),
            c.audio,
        )
        assertTrue(c.audioMenu)
        val fromEngine = controlState(np.copy(streams = Streams(emptyList())), s.copy(audioTracks = listOf(Track("1", null, "de"))))
        assertEquals(listOf(AudioChoice("de", "de", null, false)), fromEngine.audio)
        assertFalse(fromEngine.audioMenu)
        assertEquals(listOf(AudioChoice("", null, null, false)), controlState(np, s.copy(audioTracks = listOf(Track("1", null, null)))).audio)
    }

    @Test fun theLanguagesReadComeFirstInTheirOrder() {
        val tracks = listOf("de", "en", "pt-BR", "fr", "en-US", null).mapIndexed { i, tag -> Track("$i", null, tag) }
        fun order(vararg read: String) = controlState(np, s.copy(subtitleTracks = tracks), read.toList()).subtitles.map { it.language }
        assertEquals(listOf("pt-BR", "en", "en-US", "de", "fr", null), order("pt", "en"))
        assertEquals(listOf("en", "en-US", "pt-BR", "de", "fr", null), order("en-GB", "pt_PT"))
        assertEquals(tracks.map { it.language }, order("ja"))
        assertEquals(tracks.map { it.language }, order())
    }

    @Test fun audioFollowsTheLanguagesReadAndKeepsItsOriginal() {
        val streams = Streams(listOf(audio("en", original = true), audio("es"), audio("pt-BR")))
        val c = controlState(np.copy(streams = streams), s, listOf("pt"))
        assertEquals(listOf("pt-BR", "en", "es"), c.audio.map { it.id })
        assertEquals("en", c.audio.single { it.original }.id)
    }

    @Test fun translationsAndSubtitles() {
        val plain = Streams(emptyList(), listOf(Subtitle("u", "en")), translations = listOf("pt"))
        assertEquals(emptyList(), controlState(np.copy(streams = plain), s).translations)
        assertFalse(controlState(np.copy(streams = plain), s).subtitlesMenu)
        val tr = Streams(emptyList(), listOf(Subtitle("u", "en", translateUrl = "u?{lang}")), translations = listOf("pt"))
        val c = controlState(np.copy(streams = tr), s)
        assertEquals(listOf("pt"), c.translations)
        assertTrue(c.subtitlesMenu)
        assertTrue(controlState(np, s.copy(subtitleTracks = listOf(Track("1", null, "en")))).subtitlesMenu)
    }

    @Test fun aLanguageIsReadByItsPrimarySubtag() {
        val c = controlState(NowPlaying(PlayItem("s", "i", ContentType.VIDEO, "t", "u")), EngineState(), listOf("pt-BR", "en"))
        assertTrue(c.reads("pt") && c.reads("en-US"))
        assertFalse(c.reads("es") || c.reads(null))
    }

    @Test fun speedLabels() {
        assertEquals("1×", speedLabel(1f))
        assertEquals("1.15×", speedLabel(1.15f))
        assertEquals("1.25×", speedLabel(1.25f))
        assertEquals("1.5×", speedLabel(1.5f))
        assertEquals("2×", speedLabel(2f))
        assertEquals("1.25×", controlState(np, s.copy(speed = 1.25f)).speedLabel)
    }

    @Test fun scaleBoostAndSubtitleDelayCarryThroughControlState() {
        val c = controlState(
            np,
            s.copy(videoScaleMode = VideoScaleMode.CROP, volumeBoost = 1.5f, subtitleDelayMillis = -750L),
        )
        assertEquals(VideoScaleMode.CROP, c.videoScaleMode)
        assertEquals(1.5f, c.volumeBoost)
        assertEquals(-750L, c.subtitleDelayMillis)
    }

    @Test fun volumeAndMuted() {
        controlState(np, s.copy(volume = 0.8f, muted = true)).let {
            assertEquals(0f, it.volume)
            assertTrue(it.muted)
        }
        controlState(np, s.copy(volume = 0.8f)).let {
            assertEquals(0.8f, it.volume)
            assertFalse(it.muted)
        }
        controlState(np, s.copy(volume = 0f)).let {
            assertEquals(0f, it.volume)
            assertTrue(it.muted)
        }
    }
}
