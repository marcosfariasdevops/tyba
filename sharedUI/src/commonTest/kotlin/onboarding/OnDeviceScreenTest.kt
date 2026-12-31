package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_MODE_AUTO
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_MODE_MANUAL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiTitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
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
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.setAndShow
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val MB = 1_000_000L
private const val WAIT = 15_000L

/** The introduction's step for what runs on the device (docs/ui.md): its two downloads, and that a device without them has no step. */
@OptIn(ExperimentalTestApi::class)
class OnDeviceScreenTest : UiTest() {
    private val translation = FakeDeviceModels()
    private val dictation = FakeVoiceModels()
    private val english = ModelPair("en", "pt")
    private val voice = dictation.models.first()

    private suspend fun graph(translates: Boolean = true, dictates: Boolean = true): TestGraph = testGraph().also {
        it.koin.loadModules(
            listOf(
                module {
                    single<DeviceModels> { translation }
                    single<DeviceTranslator> { FakeDeviceTranslator(available = translates) }
                    single<VoiceModels> { dictation }
                    single<SpeechRecognizer> { FakeSpeechRecognizer(available = dictates) }
                    single<VoiceRecorder> { FakeVoiceRecorder() }
                },
            ),
        )
        it.prefs.setAndShow(OtherLanguagesPref, "pt-BR")
    }

    private fun ComposeUiTest.show(graph: TestGraph) {
        setContent { TestHost(graph) { OnDeviceScreen(FirstRunPage(wide = false, onImported = {})) } }
        waitFor("Everything on your device")
    }

    private fun ComposeUiTest.waitFor(text: String) = waitUntilAtLeastOneExists(hasText(text, substring = true), WAIT)

    private fun ComposeUiTest.pressTag(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.press(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    @Test fun itSaysWhatEachDownloadIsAndFetchesNothingByItself() = runComposeUiTest(400, 1200) {
        val graph = graph()
        show(graph)
        listOf("From English to Portuguese (Brazil)", "Download 52 MB", "English, Spanish, Italian and Portuguese", "Download 34 MB", "Nothing is downloaded unless you ask.").forEach { waitFor(it) }
        assertEquals(emptyMap(), translation.downloads.value)
        assertEquals(emptyMap(), dictation.downloads.value)
        assertFalse(graph.prefs.prefValue(AiEnabledPref))
    }

    @Test fun translationIsReadyOnDemandAndLeadsToWhoTranslatesAndWhen() = runComposeUiTest(400, 1200) {
        val graph = graph()
        show(graph)
        pressTag("device-translation-download")
        translation.progress(english, 18 * MB)
        waitFor("Downloading · 18 of 52 MB")
        waitFor("You can finish: the download goes on.")
        translation.arrive(english)
        waitFor("Ready. The original stays available.")
        waitUntilAtLeastOneExists(hasText("Who translates and when") and hasText("This device · only when you ask"), WAIT)
        assertTrue(graph.prefs.prefValue(AiEnabledPref))
        assertEquals(AI_MODE_MANUAL, graph.prefs.prefValue(AiTitlesPref))
        press("Who translates and when")
        waitFor("Apply to everything")
        press("Automatic")
        press("Apply to everything")
        waitUntilDoesNotExist(hasText("Apply to everything"), WAIT)
        waitFor("This device · automatic")
        TranslatedField.entries.forEach { assertEquals(AI_MODE_AUTO, graph.prefs.prefValue(it.mode)) }
    }

    @Test fun dictationIsFetchedAndBothReadySaysWhereToChangeThem() = runComposeUiTest(400, 1200) {
        val graph = graph()
        graph.prefs.set(VoiceTypingPref, false)
        translation.arrive(english)
        show(graph)
        pressTag("device-dictation-download")
        waitFor("Downloading · 0 of 34 MB")
        dictation.arrive(voice)
        waitFor("Ready. Use the microphone in a text field.")
        waitFor("You can delete or change this in Settings.")
        // why: the microphone comes back once the files are here, a moment after the card says so
        withTimeout(WAIT) { graph.prefs.pref(VoiceTypingPref).first { it } }
    }

    @Test fun aDownloadCanBeCancelled() = runComposeUiTest(400, 1200) {
        show(graph())
        pressTag("device-translation-download")
        waitFor("Downloading · 0 of 52 MB")
        pressTag("device-translation-cancel")
        waitFor("Download 52 MB")
        assertEquals(emptyMap(), translation.downloads.value)
    }

    @Test fun aMeteredConnectionIsAskedAboutFirst() = runComposeUiTest(400, 1200) {
        val graph = graph()
        graph.device.metered.value = true
        show(graph)
        pressTag("device-translation-download")
        waitFor("This connection is metered.")
        assertEquals(emptyMap(), translation.downloads.value)
        press("Download")
        waitFor("Downloading · 0 of 52 MB")
        assertEquals(listOf(english), translation.overMetered)
        pressTag("device-dictation-download")
        waitFor("This connection is metered.")
        assertEquals(emptyMap(), dictation.downloads.value)
        onNodeWithTag("voice-ask-download").performClick()
        waitFor("Downloading · 0 of 34 MB")
        assertEquals(listOf(voice), dictation.overMetered)
    }

    @Test fun aFailedDownloadSaysWhyAndStartsAgain() = runComposeUiTest(400, 1200) {
        show(graph())
        translation.fail(english, ModelProblem.METERED)
        waitFor("The connection is metered")
        press("Download anyway")
        waitFor("Downloading · 0 of 52 MB")
        assertEquals(listOf(english), translation.overMetered)
        dictation.fail(voice, ModelProblem.STOPPED)
        waitFor("The download stopped")
        press("Try again")
        waitFor("Downloading · 0 of 34 MB")
        assertEquals(emptyList(), dictation.overMetered)
    }

    @Test fun aDownloadGoesOnAfterTheStepIsLeft() = runComposeUiTest(400, 1200) {
        val graph = graph()
        var open by mutableStateOf(true)
        setContent { TestHost(graph) { if (open) OnDeviceScreen(FirstRunPage(wide = false, onImported = {})) } }
        waitFor("Download 52 MB")
        pressTag("device-translation-download")
        waitFor("Downloading · 0 of 52 MB")
        open = false
        waitForIdle()
        assertEquals<Map<ModelPair, ModelDownload>>(mapOf(english to ModelDownload.Running(0, 52 * MB)), translation.downloads.value)
    }

    @Test fun whatTheDeviceCannotDoHasNoCard() = runComposeUiTest(400, 1200) {
        show(graph(translates = false))
        waitFor("Dictate without sending anything to the internet.")
        waitFor("Voice typing")
        onNodeWithTag("device-translation-download").assertDoesNotExist()
    }

    @Test fun aTargetNoModelWritesHasNoTranslation() = runComposeUiTest(400, 1200) {
        val graph = graph()
        graph.prefs.setAndShow(OtherLanguagesPref, "ko")
        show(graph)
        waitUntilDoesNotExist(hasText("Translation"), WAIT)
        waitFor("Download 34 MB")
    }

    @Test fun theIntroductionHasFiveStepsWhereThereIsSomethingToOffer() = runComposeUiTest {
        val graph = graph(translates = false)
        setContent { TestApp(graph, testPlayerUi(graph), firstRun = true) }
        waitUntilAtLeastOneExists(hasContentDescription("Step 1 of 5"), WAIT)
    }

    @Test fun aDeviceThatCanDoNeitherSkipsTheStep() = runComposeUiTest {
        val graph = graph(translates = false, dictates = false)
        setContent { TestApp(graph, testPlayerUi(graph), firstRun = true) }
        waitUntilAtLeastOneExists(hasContentDescription("Step 1 of 4"), WAIT)
    }
}
