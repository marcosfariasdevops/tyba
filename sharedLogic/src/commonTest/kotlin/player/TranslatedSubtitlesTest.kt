package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiLengthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiSubtitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DeviceNeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ModelServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.deviceGraph
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.inPortuguese
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MINUTE = 60_000L

/** docs/player.md, "Subtitles": the ones AI makes of what plays, which are one more track of the engine. */
@OptIn(ExperimentalCoroutinesApi::class)
class TranslatedSubtitlesTest {
    private val engine = FakeEngine()
    private val nowPlaying = MutableStateFlow<NowPlaying?>(null)
    private var wanted: String? = ""
    private var gone = 0
    private var cues = List(3) { TranscriptCue(it * MINUTE, (it + 1) * MINUTE, "Line $it") }

    private val english = Subtitle("https://e/en.vtt", "en")

    private fun play(vararg subtitles: Subtitle, translations: List<String> = emptyList(), spoken: String = "en") {
        val item = PlayItem("x", "video", ContentType.VIDEO, "A video", "https://e/v")
        val streams = Streams(listOf(Stream("https://e/a.m4a", StreamKind.AUDIO_ONLY, language = spoken, original = true)), subtitles.toList(), translations)
        engine.state.update { it.copy(loaded = true, started = true, subtitleTracks = subtitles.map { s -> Track(s.url, s.label, s.language) }) }
        nowPlaying.value = NowPlaying(item, loading = false, streams = streams)
    }

    private fun TestScope.follow(graph: TestGraph): TranslatedSubtitles {
        val host = SubtitleHost(engine, nowPlaying, { _, _ -> cues }, { wanted }, { gone++ })
        return TranslatedSubtitles(host, graph.get(), tempDirectory(), UnconfinedTestDispatcher(testScheduler)).also { backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { it.run() } }
    }

    private suspend fun TranslatedSubtitles.await(status: FieldStatus): AiSubtitles = assertNotNull(state.first { it?.status == status })

    private val shown get() = engine.shownLines.getValue(assertNotNull(engine.state.value.aiTrack).id).map { it.text }

    private suspend fun TestGraph.end() {
        stop()
        db.close()
    }

    @Test fun onDemandTheyWaitForThePersonAndAreATrackOfTheEngine() = runTest {
        val graph = ModelServer(this).graph(TranslatedField.SUBTITLE, automatic = false)
        val made = follow(graph)
        wanted = "pt"
        play(english)
        assertEquals(AiSubtitles("en", "pt-BR", made.await(FieldStatus.OFFERED).providerId, "Home"), made.state.value)
        assertNull(engine.state.value.aiTrack)
        made.pick(null)
        assertNull(made.await(FieldStatus.DONE).aheadMillis)
        assertTrue(made.selected)
        assertEquals(List(3) { "Line $it pt" }, shown)
        assertEquals("pt-BR", engine.state.value.aiTrack?.language)
        // mpv reads the file
        assertTrue("Line 2 pt" in engine.added.single().url.toPath().readText())
        assertEquals(listOf("en"), engine.state.value.ownSubtitles.map { it.language })
        graph.end()
    }

    @Test fun byThemselvesTheyStartWhereCaptionsAreWantedInALanguageOneReads() = runTest {
        val graph = ModelServer(this).graph(TranslatedField.SUBTITLE, automatic = true)
        val made = follow(graph)
        // off
        play(english)
        made.await(FieldStatus.OFFERED)
        // in the original, which the person does not read
        wanted = "en"
        made.clear()
        nowPlaying.value = null
        play(english)
        made.await(FieldStatus.DONE)
        // a track picked by its name
        wanted = null
        made.clear()
        nowPlaying.value = null
        play(english)
        made.await(FieldStatus.OFFERED)
        graph.end()
    }

    @Test fun whatTheSourceHasInThePersonsLanguageComesFirst() = runTest {
        val graph = ModelServer(this).graph(TranslatedField.SUBTITLE, automatic = true)
        val made = follow(graph)
        wanted = "pt"
        play(english, Subtitle("https://e/pt.vtt", "pt"))
        testScheduler.runCurrent()
        assertNull(made.state.value)
        play(english.copy(translateUrl = "https://e/{lang}"), translations = listOf("pt", "ja"))
        testScheduler.runCurrent()
        assertNull(made.state.value)
        play(english)
        made.await(FieldStatus.DONE)
        // one inside the file, which only the engine knows
        engine.state.update { it.copy(selectedSubtitle = it.aiTrack?.id, subtitleTracks = it.subtitleTracks + Track("7", "Português", "por")) }
        made.state.first { it == null }
        assertEquals(1, gone)
        graph.end()
    }

    @Test fun theBestTrackIsTheOneTheyAreMadeFrom() = runTest {
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = false, FakeDeviceModels(), FakeDeviceTranslator(), ModelPair("en", "pt"))
        val made = follow(graph)
        play(Subtitle("https://e/ja.vtt", "ja"), english.copy(auto = true), spoken = "ja")
        assertEquals("en", made.await(FieldStatus.OFFERED).from)
        // no files, yet they can be had
        nowPlaying.value = null
        play(Subtitle("https://e/ja.vtt", "ja"))
        val missing = made.state.first { it?.from == "ja" }
        assertEquals(DeviceNeed.FILES, missing?.need)
        assertEquals("device", missing?.providerId)
        // no models at all
        nowPlaying.value = null
        play(Subtitle("https://e/eu.vtt", "eu"))
        made.state.first { it == null }
        graph.end()
    }

    @Test fun aPickWaitsForTheFilesOfItsLanguage() = runTest {
        val models = FakeDeviceModels()
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = false, models, FakeDeviceTranslator(), ModelPair("en", "pt"))
        val made = follow(graph)
        play(Subtitle("https://e/ja.vtt", "ja"), spoken = "ja")
        made.state.first { it?.need == DeviceNeed.FILES }
        models.download(ModelPair("ja", "pt"))
        made.pick(null)
        made.await(FieldStatus.RUNNING)
        assertNull(engine.state.value.aiTrack)
        models.arrive(ModelPair("ja", "pt"))
        made.await(FieldStatus.DONE)
        assertEquals("Line 0 pt-BR", shown.first())
        graph.end()
    }

    @Test fun aTranscriptWithoutALanguageIsInTheOneThatIsSpokenOrNamed() = runTest {
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = false, FakeDeviceModels(), FakeDeviceTranslator(), ModelPair("en", "pt"))
        val made = follow(graph)
        val transcript = Subtitle("https://e/t.vtt", "und")
        play(transcript)
        assertEquals("en", made.await(FieldStatus.OFFERED).from)
        made.clear()
        nowPlaying.value = null
        val item = PlayItem("x", "other", ContentType.PODCAST, "An episode", "https://e/o")
        nowPlaying.value = NowPlaying(item, loading = false, streams = Streams(listOf(Stream("https://e/o.mp3", StreamKind.PROGRESSIVE)), listOf(transcript)))
        assertEquals(DeviceNeed.LANGUAGE, made.state.first { it?.need != null }?.need)
        made.pick("en")
        assertEquals("en", made.await(FieldStatus.DONE).from)
        graph.end()
    }

    @Test fun theEngineGetsMoreLinesBeforeTheOnesItHasRunOut() = runTest {
        // a request holds one line
        cues = List(40) { TranscriptCue(it * MINUTE, (it + 1) * MINUTE, "Line number $it of a long story") }
        val graph = ModelServer(this).graph(TranslatedField.SUBTITLE, automatic = true)
        graph.prefs.set(AiLengthPref, "10")
        val made = follow(graph)
        wanted = "pt"
        play(english)
        // a server is asked no further than five minutes ahead
        assertEquals(6 * MINUTE, made.state.first { it?.aheadMillis == 6 * MINUTE }?.aheadMillis)
        assertEquals("Line number 0 of a long story pt", shown.first())
        assertEquals("Line number 39 of a long story", shown.last())
        engine.state.update { it.copy(positionMillis = 6 * MINUTE) }
        made.state.first { it?.aheadMillis == 6 * MINUTE }
        assertEquals("Line number 6 of a long story pt", shown[6])
        assertEquals(1, engine.added.size)
        graph.end()
    }

    @Test fun aFailureLeavesTheSubtitlesInUseAloneAndCanBeTriedAgain() = runTest {
        val server = ModelServer(this) { null }
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = false)
        val made = follow(graph)
        play(english)
        made.await(FieldStatus.OFFERED)
        made.pick(null)
        assertEquals(TranslationFailure.NO_ANSWER, made.await(FieldStatus.FAILED).failure)
        assertNull(engine.state.value.aiTrack)
        server.reply = { inPortuguese(it) }
        made.pick(null)
        made.await(FieldStatus.DONE)
        graph.end()
    }

    @Test fun aTrackThatCannotBeReadIsSaid() = runTest {
        val graph = ModelServer(this).graph(TranslatedField.SUBTITLE, automatic = false)
        val made = follow(graph)
        cues = emptyList()
        play(english)
        made.await(FieldStatus.OFFERED)
        made.pick(null)
        assertNull(made.await(FieldStatus.FAILED).failure)
        graph.end()
    }

    @Test fun theyComeBackWithEachLoadOfTheItemAndEndWithIt() = runTest {
        val graph = ModelServer(this).graph(TranslatedField.SUBTITLE, automatic = false)
        val made = follow(graph)
        play(english)
        made.await(FieldStatus.OFFERED)
        made.pick(null)
        made.await(FieldStatus.DONE)
        engine.state.update { it.copy(subtitleTracks = emptyList()) }
        made.loaded()
        assertEquals(List(3) { "Line $it pt" }, shown)
        engine.state.update { it.copy(subtitleTracks = emptyList()) }
        made.clear()
        made.loaded()
        assertNull(engine.state.value.aiTrack)
        graph.end()
    }

    @Test fun nobodyChosenMeanwhileGivesBackTheOnesOfTheSource() = runTest {
        val graph = ModelServer(this).graph(TranslatedField.SUBTITLE, automatic = false)
        val made = follow(graph)
        play(english)
        made.await(FieldStatus.OFFERED)
        made.pick(null)
        made.await(FieldStatus.DONE)
        engine.state.update { it.copy(selectedSubtitle = it.aiTrack?.id) }
        graph.get<TranslationProviders>().choose(null, listOf(TranslatedField.SUBTITLE))
        assertNull(made.state.first { it?.providerId == null }?.providerId)
        assertEquals(1, gone)
        // one that is left on purpose is not given back
        made.leave()
        graph.prefs.set(AiSubtitlesPref, "manual")
        made.state.first { it?.providerId != null }
        assertEquals(false, made.selected)
        assertEquals(1, gone)
        graph.end()
    }
}
