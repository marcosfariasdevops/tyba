package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A field that keeps each text it was told, one list for each time someone began to speak. */
private class Field : VoiceInput {
    val said = mutableListOf<MutableList<String>>()

    override fun begin() {
        said += mutableListOf<String>()
    }

    override fun say(text: String) {
        said.last() += text
    }
}

/** [inner], whose models take until [free] to close, as a native call at hand makes them. */
private class SlowToClose(private val inner: SpeechRecognizer, private val free: CompletableDeferred<Unit>) : SpeechRecognizer by inner {
    override suspend fun load(directory: Path, group: String): SpeechModel {
        val model = inner.load(directory, group)
        return object : SpeechModel by model {
            override suspend fun close() {
                withContext(NonCancellable) { free.await() }
                model.close()
            }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceTypingTest {
    private val models = FakeVoiceModels()
    private val group = models.models.first()
    private val recorder = FakeVoiceRecorder()
    private val access = FakeMicrophoneAccess()
    private val field = Field()

    private fun TestScope.dispatcher() = UnconfinedTestDispatcher(testScheduler)

    // why: what voice typing shows must be there right after the press, without a turn of the scheduler
    private fun TestScope.scope() = CoroutineScope(backgroundScope.coroutineContext + dispatcher())

    private fun TestScope.typing(
        recognizer: SpeechRecognizer? = FakeSpeechRecognizer(SpeechText("", " frieren"), SpeechText("Frieren", " além da"), last = "Frieren além da jornada"),
        graph: TestGraph = testGraph(dispatcher = dispatcher()),
    ) = VoiceTyping(models, recognizer, recorder, access, graph.prefs, graph.device, scope(), dispatcher())

    private fun TestScope.press(typing: VoiceTyping, input: VoiceInput = field, appLanguage: String = "pt-BR") = launch(dispatcher()) { typing.press(input, appLanguage) }

    private fun VoiceTyping.step() = session.value?.step

    @Test fun textAppearsWhileThePersonSpeaksAndTheLastWordsComeAfterTheStop() = runTest {
        models.arrive(group)
        val recognizer = FakeSpeechRecognizer(SpeechText("", "frieren"), SpeechText("Frieren", " além da"), last = "Frieren além da jornada")
        val typing = typing(recognizer)
        val speaking = press(typing)
        assertEquals(VoiceStep.Opening, typing.step())
        recorder.hear()
        assertEquals(VoiceStep.Listening("pt-BR"), typing.step())
        assertTrue(typing.level.value > 0)
        recorder.hear()
        typing.stop()
        assertEquals(listOf("frieren", "Frieren além da", "Frieren além da jornada"), field.said.single())
        assertNull(typing.session.value)
        assertEquals(0f, typing.level.value)
        assertTrue(speaking.isCompleted)
        assertEquals(0, recorder.open)
        assertEquals(emptyList(), recognizer.loaded)
        assertEquals(listOf("pt-BR"), recognizer.languages)
    }

    @Test fun stoppingBeforeTheFirstSoundWritesNothing() = runTest {
        models.arrive(group)
        val typing = typing()
        press(typing)
        typing.stop()
        assertNull(typing.session.value)
        assertEquals(emptyList(), field.said.single())
    }

    @Test fun aFieldThatGoesAwayClosesTheMicrophone() = runTest {
        models.arrive(group)
        val recognizer = FakeSpeechRecognizer(SpeechText("a", ""))
        val typing = typing(recognizer)
        val speaking = press(typing)
        recorder.hear()
        speaking.cancel()
        assertNull(typing.session.value)
        assertEquals(0, recorder.open)
        assertEquals(emptyList(), recognizer.loaded)
    }

    @Test fun aSecondFieldTakesTheMicrophoneFromTheFirst() = runTest {
        models.arrive(group)
        val typing = typing()
        val first = press(typing)
        recorder.hear()
        val other = Field()
        press(typing, other)
        recorder.hear()
        assertTrue(first.isCompleted)
        assertEquals("Frieren além da jornada", field.said.single().last(), "the last words of the first are not lost")
        assertEquals(1, recorder.open)
        assertEquals(other, typing.session.value?.input)
        assertEquals(1, other.said.single().size)
        typing.takeOver(field)
        assertEquals(1, recorder.open)
        typing.takeOver(other)
        assertEquals(0, recorder.open)
    }

    @Test fun onlyTheLastOfSeveralPressesRecords() = runTest {
        models.arrive(group)
        val free = CompletableDeferred<Unit>()
        val typing = typing(SlowToClose(FakeSpeechRecognizer(SpeechText("a", "")), free))
        press(typing)
        recorder.hear()
        val other = Field()
        val early = press(typing, other)
        assertEquals(0, recorder.open, "the first closed its microphone at once")
        val late = press(typing, other)
        assertTrue(early.isCompleted)
        free.complete(Unit)
        assertEquals(1, recorder.open)
        assertEquals(1, other.said.size)
        recorder.hear()
        typing.stop()
        assertEquals(0, recorder.open)
        assertTrue(late.isCompleted)
        assertNull(typing.session.value)
    }

    @Test fun aStopAlsoEndsThePressThatWaits() = runTest {
        models.arrive(group)
        val free = CompletableDeferred<Unit>()
        val typing = typing(SlowToClose(FakeSpeechRecognizer(SpeechText("a", "")), free))
        press(typing)
        recorder.hear()
        val waits = press(typing, Field())
        typing.stop()
        free.complete(Unit)
        assertTrue(waits.isCompleted)
        assertEquals(0, recorder.open)
        assertNull(typing.session.value)
    }

    @Test fun anotherLanguageGoesOnAfterWhatWasSaidAndStays() = runTest {
        models.arrive(group)
        val recognizer = FakeSpeechRecognizer(SpeechText("a", ""))
        val typing = typing(recognizer)
        press(typing)
        recorder.hear()
        typing.speakIn("en")
        assertEquals(2, field.said.size)
        recorder.hear()
        assertEquals(VoiceStep.Listening("en"), typing.step())
        typing.stop()
        press(typing)
        recorder.hear()
        assertEquals(listOf("pt-BR", "en", "en"), recognizer.languages)
        typing.stop()
    }

    @Test fun itStartsInTheLanguageOfTheSettingsAndInEnglishWithoutAModel() = runTest {
        val graph = testGraph(dispatcher = dispatcher())
        val typing = typing(graph = graph)
        press(typing, appLanguage = "xx")
        assertEquals(group, assertIs<VoiceStep.Confirm>(typing.step()).languages.model)
        graph.prefs.set(VoiceLanguagePref, "ja")
        press(typing)
        assertEquals("ja", assertIs<VoiceStep.Confirm>(typing.step()).languages.model.name)
    }

    @Test fun theFirstUseAsksShowsTheDownloadAndEndsWithIt() = runTest {
        val typing = typing()
        press(typing)
        assertEquals(VoiceStep.Confirm(VoiceLanguages(group, 34_000_000), metered = false), typing.step())
        assertEquals(emptyMap(), models.downloads.value)
        typing.download()
        models.progress(group, 18_000_000)
        assertEquals(VoiceStep.Downloading(group, 18_000_000, 34_000_000), typing.step())
        models.arrive(group)
        assertNull(typing.session.value)
        assertEquals(0, recorder.open)
    }

    @Test fun closingTheDownloadEndsIt() = runTest {
        val typing = typing()
        press(typing)
        typing.close()
        assertNull(typing.session.value)
        press(typing)
        typing.download()
        typing.close()
        assertEquals(emptyMap(), models.downloads.value)
        assertNull(typing.session.value)
    }

    @Test fun leavingTheFieldKeepsTheDownloadAndComingBackShowsIt() = runTest {
        val typing = typing()
        press(typing)
        typing.download()
        typing.leave(field)
        assertNull(typing.session.value)
        press(typing)
        assertEquals(VoiceStep.Downloading(group, 0, 34_000_000), typing.step())
    }

    @Test fun aMeteredConnectionIsSaidAndAllowedByTheSamePress() = runTest {
        val graph = testGraph(dispatcher = dispatcher())
        val typing = typing(graph = graph)
        graph.device.metered.value = true
        press(typing)
        assertTrue(assertIs<VoiceStep.Confirm>(typing.step()).metered)
        typing.download()
        assertEquals(listOf(group), models.overMetered)
    }

    @Test fun aDownloadThatFailedIsTriedAgainAndOverMeteredOnlyWhenThatWasWhy() = runTest {
        val typing = typing()
        press(typing)
        typing.download()
        models.fail(group, ModelProblem.STOPPED)
        assertEquals(VoiceStep.DownloadFailed(group, ModelProblem.STOPPED), typing.step())
        typing.download()
        assertIs<VoiceStep.Downloading>(typing.step())
        assertEquals(emptyList(), models.overMetered)
        models.fail(group, ModelProblem.METERED)
        typing.download()
        assertEquals(listOf(group), models.overMetered)
        models.fail(group, ModelProblem.MISMATCH)
        typing.close()
        assertNull(typing.session.value)
        assertEquals(emptyMap(), models.downloads.value)
    }

    @Test fun thePermissionIsAskedOnceAndThenItListens() = runTest {
        models.arrive(group)
        val refused = FakeVoiceRecorder(MicrophoneNotAllowedException())
        val asks = FakeMicrophoneAccess(answer = true) { refused.refusal = null }
        val graph = testGraph(dispatcher = dispatcher())
        val typing = VoiceTyping(models, FakeSpeechRecognizer(SpeechText("a", "")), refused, asks, graph.prefs, graph.device, scope(), dispatcher())
        press(typing)
        refused.hear()
        assertEquals(1, asks.asked)
        assertIs<VoiceStep.Listening>(typing.step())
        typing.stop()
    }

    @Test fun aRefusalSaysSoAndLeadsToTheSettings() = runTest {
        models.arrive(group)
        recorder.refusal = MicrophoneNotAllowedException()
        val typing = typing()
        press(typing)
        assertEquals(1, access.asked)
        assertEquals(VoiceStep.NotAllowed, typing.step())
        typing.openSettings()
        assertEquals(1, access.settingsOpened)
        assertNull(typing.session.value)
    }

    @Test fun whatWentWrongIsSaidAndWhatWasHeardBeforeItStays() = runTest {
        models.arrive(group)
        val typing = typing()
        recorder.refusal = NoMicrophoneException()
        press(typing)
        assertEquals(VoiceStep.Failed(VoiceFailure.NO_MICROPHONE), typing.step())
        recorder.refusal = null
        press(typing)
        recorder.hear()
        recorder.lose(MicrophoneFailedException("unplugged"))
        assertEquals(VoiceStep.Failed(VoiceFailure.MICROPHONE), typing.step())
        assertEquals("Frieren além da jornada", field.said.last().last())
        val broken = typing(FakeSpeechRecognizer(fails = true))
        press(broken)
        recorder.hear()
        assertEquals(VoiceStep.Failed(VoiceFailure.RECOGNITION), broken.step())
        broken.close()
        assertNull(broken.session.value)
    }

    @Test fun fieldsHaveAMicrophoneOnlyWhereItWorksAndWhileItIsOn() = runTest {
        val graph = testGraph(dispatcher = dispatcher())
        val typing = typing(graph = graph)
        assertTrue(typing.offered.first())
        graph.prefs.set(VoiceTypingPref, false)
        assertFalse(typing.offered.first())
        assertTrue(typing.available.first())
        assertFalse(typing(FakeSpeechRecognizer(available = false)).offered.first())
        assertFalse(typing(recognizer = null).available.first())
    }

    @Test fun theSettingsSeeWhatIsHereAndRemoveIt() = runTest {
        val graph = testGraph(dispatcher = dispatcher())
        val typing = typing(graph = graph)
        assertEquals(emptyList(), typing.installed.first())
        models.arrive(group)
        assertEquals(listOf(VoiceLanguages(group, 34_000_000)), typing.installed.first())
        assertFalse(group in typing.missing.first().map { it.model })
        graph.prefs.set(VoiceLanguagePref, "pt")
        typing.speakIn("en")
        typing.remove(group)
        assertNull(graph.prefs.prefValue(VoiceLanguagePref))
        assertEquals(emptyList(), typing.installed.first())
    }

    @Test fun aLanguageWorksOnceBothOfItsFilesAreImported() = runTest {
        val typing = typing()
        assertNull(typing.gap())
        typing.import(Buffer().writeUtf8("ja.tzf.gz"))
        assertEquals(VoiceGap.DETECTOR, typing.gap())
        assertEquals(2_000_000, typing.missing.first().first { it.model.name == "ja" }.bytes)
        typing.import(Buffer().writeUtf8(typing.detector))
        assertNull(typing.gap())
        assertEquals("ja", typing.installed.first().single().model.name)
        typing.remove(typing.installed.first().single().model)
        typing.import(Buffer().writeUtf8(typing.detector))
        assertEquals(VoiceGap.LANGUAGE, typing.gap())
    }

    @Test fun aTagStandsForOneLanguageOfItsModel() = runTest {
        val typing = typing()
        assertEquals("pt", typing.language("pt-BR"))
        assertEquals("ja", typing.language("ja"))
        assertNull(typing.language("xx"))
    }

    @Test fun silenceIsStillAndLoudSpeechIsHigh() {
        assertEquals(0f, loudness(FloatArray(0)))
        assertEquals(0f, loudness(FloatArray(100)))
        assertEquals(1f, loudness(FloatArray(100) { 0.9f }))
        assertTrue(loudness(FloatArray(100) { 0.02f }) in 0.2f..0.8f)
    }
}
