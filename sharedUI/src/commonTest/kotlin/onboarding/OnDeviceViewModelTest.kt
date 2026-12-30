package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_MODE_MANUAL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiAssistant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiTitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderSave
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeSpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeVoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeVoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTypingPref
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a download of the introduction turns on (docs/ui.md): only what stays on this device, and only once its files are here. */
@OptIn(ExperimentalCoroutinesApi::class)
class OnDeviceViewModelTest : UiTest() {
    private val translation = FakeDeviceModels()
    private val dictation = FakeVoiceModels()
    private val english = ModelPair("en", "pt")
    private val voice = dictation.models.first()
    private val made = mutableListOf<ViewModel>()

    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private suspend fun graph(): TestGraph = testGraph().also {
        it.koin.loadModules(
            listOf(
                module {
                    single<DeviceModels> { translation }
                    single<DeviceTranslator> { FakeDeviceTranslator() }
                    single<VoiceModels> { dictation }
                    single<SpeechRecognizer> { FakeSpeechRecognizer() }
                    single<VoiceRecorder> { FakeVoiceRecorder() }
                },
            ),
        )
        it.prefs.set(OtherLanguagesPref, "pt-BR")
    }

    private fun viewModel(graph: TestGraph) = OnDeviceViewModel(graph.get(), graph.get(), graph.get(), graph.get(), graph.prefs, graph.scope).also { made += it }

    /** Saves an outside service the person allowed, which translates titles and descriptions as a first provider does. */
    private suspend fun outside(graph: TestGraph): String {
        val providers = graph.get<TranslationProviders>()
        val id = (providers.save(ProviderDraft(name = "Router", baseUrl = "https://example.org/v1", model = "m1", external = true)) as ProviderSave.Saved).id
        providers.allow(id, true)
        return id
    }

    private suspend fun TestGraph.translates(id: String): Set<TranslatedField> = get<TranslationProviders>().saved.first().firstOrNull { it.id == id }?.translates.orEmpty()

    /** Presses the button of translation, and returns once its download runs. */
    private suspend fun OnDeviceViewModel.translate(): Job {
        val offer = state.mapNotNull { it?.translation }.first { it.from.code == "en" }
        return translate(offer, overMetered = false).also { translation.downloads.first { english in it } }
    }

    private suspend fun OnDeviceViewModel.dictate(): Job {
        val offer = state.mapNotNull { it?.dictation }.first()
        return dictate(offer, overMetered = false).also { dictation.downloads.first { voice in it } }
    }

    @Test fun aProviderFromBeforeGetsNoText() = runTest {
        val graph = graph()
        val id = outside(graph)
        val press = viewModel(graph).translate()
        translation.arrive(english)
        press.join()
        assertFalse(graph.prefs.prefValue(AiEnabledPref))
        assertNull(graph.get<AiAssistant>().provider.first())
        // what the person chose is not lost either
        assertTrue(graph.translates(id).isNotEmpty())
        graph.stop()
    }

    @Test fun aProviderThatOnlyAssistsGetsNoTextEither() = runTest {
        val graph = graph()
        val id = outside(graph)
        // why: a first provider gets titles and descriptions alone, which this device takes over, so it assists only while another kind of text is its own
        graph.get<TranslationProviders>().choose(id, TranslatedField.entries)
        graph.get<TranslationProviders>().choose(null)
        val press = viewModel(graph).translate()
        translation.arrive(english)
        press.join()
        assertFalse(graph.prefs.prefValue(AiEnabledPref))
        assertNull(graph.get<AiAssistant>().provider.first())
        graph.stop()
    }

    @Test fun choosingThisDeviceInsteadTurnsAiOnForItAlone() = runTest {
        val graph = graph()
        val id = outside(graph)
        translation.arrive(english)
        viewModel(graph).choose(DEVICE_PROVIDER, automatic = false, allow = false).join()
        assertTrue(graph.prefs.prefValue(AiEnabledPref))
        assertEquals(emptySet(), graph.translates(id))
        assertEquals(TranslatedField.entries.toSet(), graph.translates(DEVICE_PROVIDER))
        graph.stop()
    }

    @Test fun withAiOnAndNoProviderTitlesStayOnDemand() = runTest {
        val graph = graph()
        graph.prefs.set(AiEnabledPref, true)
        val press = viewModel(graph).translate()
        assertEquals(AI_MODE_MANUAL, graph.prefs.prefValue(AiTitlesPref))
        translation.arrive(english)
        press.join()
        assertEquals(AI_MODE_MANUAL, graph.prefs.prefValue(AiTitlesPref))
        assertEquals(setOf(TranslatedField.TITLE, TranslatedField.DESCRIPTION), graph.translates(DEVICE_PROVIDER))
        graph.stop()
    }

    @Test fun aTranslationDownloadThatDoesNotEndWellLeavesAiOff() = runTest {
        val graph = graph()
        val vm = viewModel(graph)
        val cancelled = vm.translate()
        vm.cancel(vm.state.mapNotNull { it?.translation }.first())
        cancelled.join()
        assertFalse(graph.prefs.prefValue(AiEnabledPref))
        val failed = vm.translate()
        translation.fail(english, ModelProblem.STOPPED)
        failed.join()
        assertFalse(graph.prefs.prefValue(AiEnabledPref))
        val again = vm.translate()
        translation.arrive(english)
        again.join()
        assertTrue(graph.prefs.prefValue(AiEnabledPref))
        graph.stop()
    }

    @Test fun aDictationDownloadThatDoesNotEndWellLeavesTheMicrophoneOff() = runTest {
        val graph = graph()
        graph.prefs.set(VoiceTypingPref, false)
        val vm = viewModel(graph)
        val cancelled = vm.dictate()
        vm.cancel(vm.state.mapNotNull { it?.dictation }.first())
        cancelled.join()
        assertFalse(graph.prefs.prefValue(VoiceTypingPref))
        val failed = vm.dictate()
        dictation.fail(voice, ModelProblem.STORAGE)
        failed.join()
        assertFalse(graph.prefs.prefValue(VoiceTypingPref))
        val again = vm.dictate()
        dictation.arrive(voice)
        again.join()
        assertTrue(graph.prefs.prefValue(VoiceTypingPref))
        graph.stop()
    }
}
