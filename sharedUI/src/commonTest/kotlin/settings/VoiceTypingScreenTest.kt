package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeSpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeVoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeVoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTypingPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** docs/voice-typing.md, Settings › Artificial intelligence › Voice typing: its switch and its languages, whatever translates. */
@OptIn(ExperimentalTestApi::class)
class VoiceTypingScreenTest : UiTest() {
    private val models = FakeVoiceModels()
    private val group = models.models.first()
    private val french = checkNotNull(models.model("fr"))

    private fun graph(available: Boolean = true): TestGraph = testGraph().also {
        it.koin.loadModules(
            listOf(
                module {
                    single<VoiceModels> { models }
                    single<SpeechRecognizer> { FakeSpeechRecognizer(available = available) }
                    single<VoiceRecorder> { FakeVoiceRecorder() }
                },
            ),
        )
    }

    private fun ComposeUiTest.show(graph: TestGraph) {
        setContent { TestHost(graph, shell = testShell(expanded = false)) { SettingsScreen(SettingsSection.AI, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitFor("Use AI")
    }

    private fun ComposeUiTest.open(graph: TestGraph) {
        show(graph)
        waitFor("Voice typing")
        onNode(hasText("Voice typing") and hasClickAction()).performScrollTo().performClick()
        waitFor("Your voice never leaves this device.")
    }

    private fun ComposeUiTest.waitFor(text: String) = waitUntilAtLeastOneExists(hasText(text, substring = true), WAIT)

    private fun ComposeUiTest.press(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    @Test fun aLanguageIsAddedAndRemoved() = runComposeUiTest(390, 1400) {
        val graph = graph()
        models.arrive(group)
        open(graph)
        waitFor("English, Spanish, Italian, Portuguese")
        waitFor("5 available, 32 to 32 MB per group")
        press("Add languages")
        onNodeWithTag("voice-add-fr-de").performClick()
        models.progress(french, 8_000_000)
        waitFor("8 of 32 MB")
        models.arrive(french)
        waitUntilAtLeastOneExists(hasText("French, German") and hasText("34 MB"), WAIT)
        graph.prefs.set(VoiceLanguagePref, "fr")
        onNodeWithContentDescription("Remove French, German").performClick()
        waitFor("Remove French, German?")
        press("Delete")
        waitUntilDoesNotExist(hasText("French, German"), WAIT)
        assertNull(graph.prefs.prefValue(VoiceLanguagePref))
    }

    @Test fun aDownloadThatFailedIsTriedAgainOrPutAway() = runComposeUiTest(390, 1400) {
        val graph = graph()
        open(graph)
        waitFor("Add languages")
        press("Add languages")
        onNodeWithTag("voice-add-fr-de").performClick()
        models.fail(french, ModelProblem.METERED)
        waitFor("The connection is metered")
        press("Download anyway")
        assertEquals(listOf(french), models.overMetered)
        models.fail(french, ModelProblem.STOPPED)
        waitFor("The download stopped")
        onNode(hasContentDescription("Cancel French, German")).performClick()
        waitForIdle()
        assertEquals(emptyMap(), models.downloads.value)
    }

    @Test fun aMeteredConnectionAsksBeforeTheDownload() = runComposeUiTest(390, 1400) {
        val graph = graph()
        graph.device.metered.value = true
        open(graph)
        waitFor("Add languages")
        press("Add languages")
        onNodeWithTag("voice-add-fr-de").performClick()
        waitFor("This connection is metered.")
        assertEquals(emptyMap(), models.downloads.value)
        onNodeWithTag("voice-ask-download").performClick()
        waitForIdle()
        assertEquals(listOf(french), models.overMetered)
    }

    @Test fun theLanguageItStartsInIsOneOfThoseHere() = runComposeUiTest(390, 1400) {
        val graph = graph()
        models.arrive(group)
        open(graph)
        waitFor("The app’s language")
        press("Start in")
        onNode(hasText("Italian")).performClick()
        waitUntilAtLeastOneExists(hasText("Start in") and hasText("Italian"), WAIT)
        assertEquals("it", graph.prefs.prefValue(VoiceLanguagePref))
    }

    @Test fun offThePageHasOnlyItsSwitch() = runComposeUiTest(390, 1400) {
        val graph = graph()
        models.arrive(group)
        open(graph)
        waitFor("Add languages")
        onNode(isToggleable() and hasText("Voice typing")).performClick()
        waitUntilDoesNotExist(hasTestTag("voice-add"), WAIT)
        assertFalse(graph.prefs.prefValue(VoiceTypingPref))
        onNode(hasText("Import from files")).assertDoesNotExist()
        onNodeWithContentDescription("Back").performClick()
        waitUntilAtLeastOneExists(hasText("Voice typing") and hasText("Off"), WAIT)
    }

    @Test fun aDeviceWithoutTheLibraryHasNoPage() = runComposeUiTest(390, 1400) {
        show(graph(available = false))
        waitForIdle()
        onNode(hasText("Voice typing")).assertDoesNotExist()
    }
}

private const val WAIT = 5_000L
