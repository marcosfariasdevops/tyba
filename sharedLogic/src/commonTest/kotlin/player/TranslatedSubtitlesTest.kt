package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiLengthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiSubtitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DeviceNeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ModelServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SubtitleTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.deviceGraph
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.inPortuguese
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import kotlin.coroutines.CoroutineContext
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
    private val gates = MutableStateFlow(ContentGate())
    private var wanted: String? = ""
    private var gone = 0
    private var cues = List(3) { TranscriptCue(it * MINUTE, (it + 1) * MINUTE, "Line $it") }

    private val english = Subtitle("https://e/en.vtt", "en")

    /** [subtitles] play in a language that is [spoken]; the engine has the first [known] of them so far. */
    private fun play(vararg subtitles: Subtitle, translations: List<String> = emptyList(), spoken: String = "en", rating: ContentRating? = null, known: Int = subtitles.size) {
        val item = PlayItem("x", "video", ContentType.VIDEO, "A video", "https://e/v", contentRating = rating)
        val streams = Streams(listOf(Stream("https://e/a.m4a", StreamKind.AUDIO_ONLY, language = spoken, original = true)), subtitles.toList(), translations)
        engine.state.update { it.copy(loaded = true, started = true, subtitleTracks = subtitles.take(known).map { s -> Track(s.url, s.label, s.language) }) }
        nowPlaying.value = NowPlaying(item, loading = false, streams = streams)
    }

    private fun TestScope.follow(graph: TestGraph, io: CoroutineDispatcher = UnconfinedTestDispatcher(testScheduler)): TranslatedSubtitles {
        val host = SubtitleHost(engine, nowPlaying, gates, { _, _ -> cues }, { wanted }, { gone++ })
        return TranslatedSubtitles(host, graph.get(), tempDirectory(), io).also { backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { it.run() } }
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

    /** The page of what plays arrives, and rates it [rating]. */
    private fun pageSays(rating: ContentRating) = nowPlaying.update { it?.copy(detail = Detail(Item("video", ContentType.VIDEO, "A video", "https://e/v", contentRating = rating))) }

    // docs/ui.md: what the content gate blurs or hides is not sent
    @Test fun whatTheGateCoversIsNotSent() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        val made = follow(graph)
        wanted = "pt"
        gates.value = ContentGate(sfwMode = true)
        nowPlaying.value = null
        play(english, rating = ContentRating.EROTICA)
        graph.get<SubtitleTranslator>().rules("x").first { it?.provider != null }
        testScheduler.runCurrent()
        assertNull(made.state.value)
        made.pick(null)
        testScheduler.runCurrent()
        assertNull(made.state.value)
        assertEquals(emptyList(), server.asked)
        gates.value = ContentGate()
        made.await(FieldStatus.DONE)
        assertEquals(1, server.asked.size)
        graph.end()
    }

    @Test fun whatThePageRatesHigherIsNoLongerSentAndIsKeptUnderThatRating() = runTest {
        var held = CompletableDeferred(Unit)
        val server = ModelServer(this) { text ->
            held.await()
            inPortuguese(text)
        }
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        val made = follow(graph)
        wanted = "pt"
        gates.value = ContentGate(sfwMode = true)
        play(english)
        pageSays(ContentRating.SAFE)
        made.await(FieldStatus.DONE)
        engine.state.update { it.copy(selectedSubtitle = it.aiTrack?.id) }
        pageSays(ContentRating.EROTICA)
        made.state.first { it == null }
        assertEquals(1, gone)
        made.clear()
        nowPlaying.value = null
        gates.value = ContentGate()
        // another track, so that nothing is saved of it
        cues = List(3) { TranscriptCue(it * MINUTE, (it + 1) * MINUTE, "Verse $it") }
        held = CompletableDeferred()
        play(english)
        pageSays(ContentRating.EROTICA)
        held.complete(Unit)
        made.await(FieldStatus.DONE)
        assertEquals(ContentRating.EROTICA, graph.db.translationHistory().page(limit = 10, offset = 0).single { "Verse" in it.sourceText }.contentRating)
        graph.end()
    }

    // why: SFW mode turned on later goes by the rating the entry was kept with
    @Test fun whatIsLeftHalfwayIsKeptUnderTheRatingOfItsPage() = runTest {
        val started = CompletableDeferred<Unit>()
        val here = FakeDeviceTranslator { text, languages ->
            if (text == "Line 1") {
                started.complete(Unit)
                awaitCancellation()
            }
            "$text ${languages.target}"
        }
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = true, FakeDeviceModels(), here, ModelPair("en", "pt"))
        follow(graph)
        wanted = "pt"
        play(english)
        started.await()
        pageSays(ContentRating.EROTICA)
        nowPlaying.value = null
        val history = graph.db.translationHistory()
        history.total().first { it == 1 }
        val kept = history.page(limit = 10, offset = 0).single()
        assertEquals(listOf("Line 0 pt-BR", "", ""), kept.result.lines())
        assertEquals(ContentRating.EROTICA, kept.contentRating)
        graph.end()
    }

    // why: Media3 tells of its tracks once it is prepared, and mpv gets them one at a time
    @Test fun tracksThatArriveOneByOneStartNothingOver() = runTest {
        val started = CompletableDeferred<Unit>()
        val held = CompletableDeferred<Unit>()
        val server = ModelServer(this) { text ->
            started.complete(Unit)
            held.await()
            inPortuguese(text)
        }
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        val made = follow(graph)
        wanted = "pt"
        play(english, Subtitle("https://e/ja.vtt", "ja"), known = 0)
        started.await()
        listOf("en", "ja").forEach { language ->
            engine.state.update { it.copy(subtitleTracks = it.subtitleTracks + Track(language, null, language)) }
        }
        held.complete(Unit)
        made.await(FieldStatus.DONE)
        assertEquals(1, server.asked.size)
        // a failure is not tried again by them either
        server.reply = { null }
        made.clear()
        nowPlaying.value = null
        cues = List(3) { TranscriptCue(it * MINUTE, (it + 1) * MINUTE, "Verse $it") }
        play(english, known = 0)
        made.await(FieldStatus.FAILED)
        engine.state.update { it.copy(subtitleTracks = it.subtitleTracks + Track("en", null, "en")) }
        assertEquals(FieldStatus.FAILED, made.state.value?.status)
        graph.end()
    }

    // why: Room answers on threads of its own, outside the test scheduler; a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.Default used in a body
    private suspend fun TestScope.waitForDatabase(threads: CoroutineDispatcher = Dispatchers.Default) {
        withContext(threads) { delay(50) }
        testScheduler.runCurrent()
    }

    /** Holds what it is given until the test runs it. */
    private class HeldDispatcher : CoroutineDispatcher() {
        val waiting = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            waiting += block
        }
    }

    @Test fun theFileIsWrittenByOneAtATime() = runTest {
        val graph = ModelServer(this).graph(TranslatedField.SUBTITLE, automatic = false)
        val disk = HeldDispatcher()
        val made = follow(graph, disk)
        play(english)
        made.await(FieldStatus.OFFERED)
        made.pick(null)
        var most = 0
        while (made.state.value?.status != FieldStatus.DONE) {
            waitForDatabase()
            most = maxOf(most, disk.waiting.size)
            disk.waiting.removeFirstOrNull()?.run()
        }
        assertEquals(1, most)
        assertEquals(List(3) { "Line $it pt" }, shown)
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
