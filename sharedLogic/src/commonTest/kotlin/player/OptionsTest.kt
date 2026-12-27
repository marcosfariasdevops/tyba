package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OptionsTest {
    private val np = NowPlaying(PlayItem(RSS_SOURCE, "a", ContentType.VIDEO, "T", "https://x/a"), loading = false)
    private val es = EngineState()

    private fun rows(
        np: NowPlaying = this.np,
        es: EngineState = this.es,
        loop: Boolean = false,
        sleep: SleepState = SleepState.Off,
        skip: Boolean = false,
        norm: Boolean = false,
    ) = playerOptions(np, controlState(np, es), loop, sleep, skip, norm)

    private fun List<OptionRow>.ids() = map { it.id }
    private fun List<OptionRow>.menu(id: OptionId) = filterIsInstance<OptionRow.Menu>().first { it.id == id }
    private fun List<OptionRow>.toggle(id: OptionId) = filterIsInstance<OptionRow.Toggle>().first { it.id == id }
    private fun OptionRow.Menu.checked() = choices.filter { it.checked }.map { it.command }
    private fun audio(lang: String, original: Boolean = false) = Stream("https://x/$lang", StreamKind.AUDIO_ONLY, language = lang, original = original)
    private val twoTracks = np.copy(streams = Streams(listOf(audio("pt"), audio("en", original = true))))

    @Test fun rowsFollowTheItem() {
        assertEquals(
            listOf(OptionId.QUALITY, OptionId.SPEED, OptionId.SLEEP_TIMER, OptionId.AUDIO_ONLY, OptionId.SKIP_SILENCE, OptionId.NORMALIZE_VOLUME, OptionId.LOOP),
            rows().ids(),
        )
        for (r in listOf(rows(np.copy(live = true)), rows(es = es.copy(live = true)))) {
            assertEquals(false, OptionId.SPEED in r.ids())
            assertEquals(false, OptionId.LOOP in r.ids())
        }
        assertEquals(false, OptionId.QUALITY in rows(np.copy(audioOnly = true)).ids())
        assertEquals(
            listOf(OptionId.QUALITY, OptionId.SPEED, OptionId.AUDIO_LANGUAGE, OptionId.SLEEP_TIMER),
            rows(twoTracks).ids().take(4),
        )
    }

    @Test fun anEngineWithoutAudioFiltersOffersNone() {
        val ids = playerOptions(np, controlState(np, es), loop = false, SleepState.Off, skipSilence = true, normalizeVolume = true, audioFilters = false).ids()
        assertEquals(listOf(OptionId.QUALITY, OptionId.SPEED, OptionId.SLEEP_TIMER, OptionId.AUDIO_ONLY, OptionId.LOOP), ids)
    }

    @Test fun qualityChecksTheCurrentPick() {
        val heights = es.copy(videoHeights = listOf(360, 720))
        val auto = rows(np.copy(quality = Quality.Auto), heights).menu(OptionId.QUALITY)
        assertEquals(listOf(Quality.Auto, Quality.Max(720), Quality.Max(360)), auto.choices.map { (it.command as PlayerCommand.SetQuality).quality })
        assertEquals(listOf<PlayerCommand>(PlayerCommand.SetQuality(Quality.Auto)), auto.checked())
        assertEquals(listOf<PlayerCommand>(PlayerCommand.SetQuality(Quality.Max(720))), rows(np.copy(quality = Quality.Max(720)), heights).menu(OptionId.QUALITY).checked())
    }

    @Test fun speedChecksOnlyTheCurrent() {
        assertEquals(listOf<PlayerCommand>(PlayerCommand.SetSpeed(1.25f)), rows(es = es.copy(speed = 1.25f)).menu(OptionId.SPEED).checked())
    }

    @Test fun audioChecksThePickOrTheOriginal() {
        fun checked(n: NowPlaying) = (rows(n).menu(OptionId.AUDIO_LANGUAGE).checked().single() as PlayerCommand.SetAudio).choice.id
        assertEquals("en", checked(twoTracks))
        assertEquals("pt", checked(twoTracks.copy(audioLanguage = "pt")))
    }

    @Test fun sleepRows() {
        fun sleep(s: SleepState) = rows(sleep = s).menu(OptionId.SLEEP_TIMER)
        assertEquals(listOf<PlayerCommand>(PlayerCommand.SleepOff), sleep(SleepState.Off).checked())
        assertEquals(listOf<PlayerCommand>(PlayerCommand.SleepAtEnd), sleep(SleepState.EndOfItem).checked())
        assertEquals(emptyList(), sleep(SleepState.Counting(1_000)).checked())
        assertEquals(PlayerCommand.SleepExtend(5), sleep(SleepState.Counting(1_000)).choices.last().command)
        assertEquals(false, sleep(SleepState.Off).choices.any { it.command is PlayerCommand.SleepExtend })
        assertEquals(SLEEP_MINUTES.map { PlayerCommand.SleepIn(it) }, sleep(SleepState.Off).choices.map { it.command }.filterIsInstance<PlayerCommand.SleepIn>())
    }

    @Test fun togglesCarryTheFlippedValue() {
        val off = rows()
        assertEquals(PlayerCommand.SetLoop(true), off.toggle(OptionId.LOOP).command)
        assertEquals(PlayerCommand.SetAudioOnly(true), off.toggle(OptionId.AUDIO_ONLY).command)
        assertEquals(PlayerCommand.SetSkipSilence(true), off.toggle(OptionId.SKIP_SILENCE).command)
        assertEquals(PlayerCommand.SetNormalizeVolume(true), off.toggle(OptionId.NORMALIZE_VOLUME).command)
        val on = rows(np.copy(audioOnly = true), loop = true, skip = true, norm = true)
        assertEquals(listOf(true, true, true, true), listOf(OptionId.LOOP, OptionId.AUDIO_ONLY, OptionId.SKIP_SILENCE, OptionId.NORMALIZE_VOLUME).map { on.toggle(it).on })
        assertEquals(PlayerCommand.SetLoop(false), on.toggle(OptionId.LOOP).command)
    }
}
