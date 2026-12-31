package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeMicrophoneAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeSpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeVoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.FakeVoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneNotAllowedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.NoMicrophoneException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpeechRecognizer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.SpeechText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceRecorder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTypingPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** docs/voice-typing.md: the microphone of a text field, what it writes there and what it says while it does. */
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class VoiceFieldTest : UiTest() {
    private val models = FakeVoiceModels()
    private val group = models.models.first()
    private val recorder = FakeVoiceRecorder()
    private val access = FakeMicrophoneAccess()
    private var text by mutableStateOf("")

    private fun graph(recognizer: SpeechRecognizer = FakeSpeechRecognizer(SpeechText("", "good"), SpeechText("good evening", ""), last = "Good evening.")): TestGraph = testGraph().also {
        it.koin.loadModules(
            listOf(
                module {
                    single<VoiceModels> { models }
                    single<SpeechRecognizer> { recognizer }
                    single<VoiceRecorder> { recorder }
                    single<MicrophoneAccess> { access }
                },
            ),
        )
    }

    private fun ComposeUiTest.showField(graph: TestGraph = graph()) {
        setContent { TestHost(graph) { VoiceTextField(text, { text = it }, Modifier.fillMaxWidth(), Modifier.testTag("field"), label = { Text("Name") }, singleLine = true) } }
        waitUntilAtLeastOneExists(hasTestTag("field"), WAIT)
    }

    private fun ComposeUiTest.press(tag: String = "voice-mic") {
        waitUntilAtLeastOneExists(hasTestTag(tag), WAIT)
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.see(part: String) = waitUntilAtLeastOneExists(hasText(part, substring = true), WAIT)

    private fun ComposeUiTest.hear() {
        recorder.hear()
        waitForIdle()
    }

    @Test fun whatIsSaidReplacesWhatWasHeardBeforeAndGoesAfterTheText() = runComposeUiTest(390, 800) {
        models.arrive(group)
        text = "Tonight"
        showField()
        press()
        hear()
        see("Listening")
        onNodeWithTag("field").assert(hasText("Tonight good"))
        hear()
        onNodeWithTag("field").assert(hasText("Tonight good evening"))
        press("voice-stop")
        onNodeWithTag("field").assert(hasText("Tonight Good evening."))
        assertEquals("Tonight Good evening.", text)
        onNodeWithTag("voice-listening").assertDoesNotExist()
        onNodeWithTag("voice-mic").assertExists()
        assertEquals(0, recorder.open)
    }

    @Test fun whatIsSaidGoesWhereTheCursorIs() = runComposeUiTest(390, 800) {
        models.arrive(group)
        text = "one two"
        showField()
        onNodeWithTag("field").performTextInputSelection(TextRange(3))
        press()
        hear()
        assertEquals("one good two", text)
        onNodeWithTag("field").performTextInput("!")
        hear()
        assertEquals("one good evening! two", text)
        onNodeWithTag("voice-stop").assertExists()
    }

    @Test fun whatIsTypedWhileItListensStaysInOrder() = runComposeUiTest(390, 800) {
        models.arrive(group)
        showField()
        press()
        hear()
        for (letter in "cat") {
            onNodeWithTag("field").performTextInput(letter.toString())
            hear()
        }
        assertEquals("good evening cat", text)
        onNodeWithTag("field").performTextInput("s")
        assertEquals("good evening cats", text)
        onNodeWithTag("voice-stop").assertExists()
    }

    @Test fun theCursorStaysWhereThePersonPutIt() = runComposeUiTest(390, 800) {
        models.arrive(group)
        text = "one"
        showField()
        press()
        hear()
        onNodeWithTag("field").performTextInputSelection(TextRange(0, 2))
        hear()
        assertEquals("one good evening", text)
        val selected = onNodeWithTag("field").fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]
        assertEquals(TextRange(0, 2), selected)
    }

    @Test fun theSameWordsAreNotGivenToTheScreenAgain() = runComposeUiTest(390, 800) {
        models.arrive(group)
        var given = 0
        setContent {
            TestHost(graph()) {
                VoiceTextField(
                    text,
                    {
                        given++
                        text = it
                    },
                )
            }
        }
        press()
        repeat(5) { hear() }
        assertEquals("good evening", text)
        assertEquals(2, given)
    }

    @Test fun aKeyTypedInASearchBarRightBeforeAWordStays() = runComposeUiTest(390, 800) {
        models.arrive(group)
        val state = TextFieldState()
        setContent { TestHost(graph()) { VoiceButton(rememberSpokenField(remember { state })) } }
        press()
        hear()
        runOnIdle {
            state.edit { append('!') }
            recorder.hear()
        }
        waitFor { state.text.toString() == "good evening!" }
        assertEquals(TextRange("good evening!".length), state.selection)
    }

    @Test fun theMicrophoneClosesUnderThePlayer() = runComposeUiTest(1000, 800) {
        models.arrive(group)
        val graph = graph()
        val ui = testPlayerUi(graph)
        setContent { TestApp(graph, ui, desktop = DesktopUi()) }
        onNode(hasText("Settings") and hasClickAction()).performClick()
        press()
        hear()
        assertEquals(1, recorder.open)
        ui.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u"))
        ui.expanded = true
        waitFor { recorder.open == 0 }
        onNodeWithTag("voice-listening").assertDoesNotExist()
    }

    @Test fun changingWhatWasSaidEndsIt() = runComposeUiTest(390, 800) {
        models.arrive(group)
        showField()
        press()
        hear()
        onNodeWithTag("field").performTextReplacement("bad")
        waitForIdle()
        assertEquals("bad", text)
        assertEquals(0, recorder.open)
        onNodeWithTag("voice-mic").assertExists()
    }

    @Test fun aFieldThatTheScreenEmptiesStopsListening() = runComposeUiTest(390, 800) {
        models.arrive(group)
        showField()
        press()
        hear()
        text = ""
        waitForIdle()
        onNodeWithTag("field").assert(hasText(""))
        assertEquals(0, recorder.open)
        assertEquals("", text)
    }

    @Test fun anotherLanguageIsPickedWhileItListens() = runComposeUiTest(390, 800) {
        models.arrive(group)
        val recognizer = FakeSpeechRecognizer(SpeechText("good", ""))
        showField(graph(recognizer))
        press()
        hear()
        press("voice-language")
        onNodeWithTag("voice-in-en").assertIsSelected()
        press("voice-in-pt")
        hear()
        assertEquals("pt", recognizer.languages.last())
        assertEquals("good good", text)
        onNodeWithTag("voice-language").assert(hasText("Português"))
    }

    @Test fun theFirstUseAsksForTheDownloadAndShowsIt() = runComposeUiTest(390, 800) {
        showField()
        press()
        see("Dictate on this device?")
        onNodeWithText("A 34 MB download, needed once, for English, Spanish, Italian and Portuguese. Your voice never leaves this device.").assertExists()
        press("voice-ask-download")
        models.progress(group, 18_000_000)
        see("Downloading voice typing · 18 of 34 MB")
        models.fail(group, ModelProblem.STOPPED)
        see("The download stopped")
        onNodeWithText("Try again").performClick()
        see("0 of 34 MB")
        models.arrive(group)
        waitUntilDoesNotExist(hasTestTag("voice-card"), WAIT)
        assertEquals(0, recorder.open)
    }

    @Test fun aMeteredConnectionIsNamedBeforeTheDownload() = runComposeUiTest(390, 800) {
        val graph = graph()
        graph.device.metered.value = true
        showField(graph)
        press()
        see("This connection is metered.")
        onNodeWithText("Download anyway").performClick()
        waitForIdle()
        assertEquals(listOf(group), models.overMetered)
        onNodeWithContentDescription("Cancel the download").performClick()
        waitForIdle()
        assertEquals(emptyMap(), models.downloads.value)
    }

    @Test fun aFileThatIsNotTheExpectedOneIsDownloadedAgain() = runComposeUiTest(390, 800) {
        showField()
        press()
        press("voice-ask-download")
        models.fail(group, ModelProblem.MISMATCH)
        see("The file is not the expected one, so it was deleted")
        onNodeWithText("Download again").performClick()
        see("0 of 34 MB")
    }

    @Test fun aRefusedMicrophoneLeadsToTheSettings() = runComposeUiTest(390, 800) {
        models.arrive(group)
        recorder.refusal = MicrophoneNotAllowedException()
        showField()
        press()
        see("Tyba can’t use the microphone")
        assertEquals(1, access.asked)
        onNodeWithText("Open settings").performClick()
        waitForIdle()
        assertEquals(1, access.settingsOpened)
        onNodeWithTag("voice-not-allowed").assertDoesNotExist()
    }

    @Test fun aDeviceWithoutAMicrophoneSaysSo() = runComposeUiTest(390, 800) {
        models.arrive(group)
        recorder.refusal = NoMicrophoneException()
        showField()
        press()
        see("This device has no microphone")
        onNodeWithContentDescription("Close").performClick()
        waitForIdle()
        onNodeWithTag("voice-card").assertDoesNotExist()
    }

    @Test fun thereIsNoMicrophoneWhileItIsOffOrWhereItCannotWork() = runComposeUiTest(390, 800) {
        val graph = graph()
        models.arrive(group)
        showField(graph)
        press()
        hear()
        graph.prefs.set(VoiceTypingPref, false)
        waitUntilDoesNotExist(hasTestTag("voice-stop"), WAIT)
        assertEquals(0, recorder.open)
        onNodeWithTag("voice-mic").assertDoesNotExist()
        onNodeWithTag("voice-listening").assertDoesNotExist()
    }

    @Test fun theBarUnderTheLastFieldOfAFormScrollsIntoView() = runComposeUiTest(390, 300) {
        models.arrive(group)
        setContent {
            TestHost(graph()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(230.dp))
                    VoiceTextField(text, { text = it }, Modifier.fillMaxWidth())
                }
            }
        }
        press()
        hear()
        onNodeWithTag("voice-listening").assertIsDisplayed()
        assertTrue(onNodeWithTag("voice-listening").fetchSemanticsNode().let { it.boundsInRoot.height == it.size.height.toFloat() }, "the whole bar is in sight")
    }

    @Test fun aFieldThatTurnsToCodeLosesItsMicrophone() = runComposeUiTest(390, 800) {
        models.arrive(group)
        var code by mutableStateOf(false)
        setContent { TestHost(graph()) { VoiceTextField(text, { text = it }, dictates = !code) } }
        press()
        hear()
        code = true
        waitFor { recorder.open == 0 }
        onNodeWithTag("voice-stop").assertDoesNotExist()
        onNodeWithTag("voice-mic").assertDoesNotExist()
    }

    /** The words of [text] as they are laid out. */
    private fun ComposeUiTest.laidOut(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        val _ = onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    @Test fun theBarOfANarrowFieldSaysItsWordWhole() = runComposeUiTest(390, 800) {
        models.arrive(group)
        setContent { TestHost(graph()) { VoiceTextField(text, { text = it }, Modifier.width(230.dp)) } }
        press()
        hear()
        onNodeWithTag("voice-language").assertIsDisplayed()
        val word = laidOut("Listening")
        assertEquals(1, word.lineCount)
        assertFalse(word.multiParagraph.didExceedMaxLines)
        assertTrue(word.getLineRight(0) <= word.size.width)
    }

    @Test fun aProblemKeepsItsWordsWholeAtALargeFont() = runComposeUiTest(390, 800) {
        setContent { CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) { TestHost(graph()) { VoiceTextField(text, { text = it }, Modifier.fillMaxWidth()) } } }
        press()
        press("voice-ask-download")
        models.fail(group, ModelProblem.METERED)
        val message = "The connection is metered"
        waitUntilAtLeastOneExists(hasText(message), WAIT)
        val words = laidOut(message)
        for (line in 0 until words.lineCount - 1) assertEquals(' ', message[words.getLineEnd(line) - 1], "a word is split after line $line")
        onNodeWithText("Download anyway").assertIsDisplayed()
    }

    @Test fun aDeviceWithoutTheLibraryHasNoMicrophone() = runComposeUiTest(390, 800) {
        showField(graph(FakeSpeechRecognizer(available = false)))
        onAllNodes(hasTestTag("voice-mic")).assertCountEquals(0)
    }

    @Test fun aSearchBarSaysOverThePageWhatItHears() = runComposeUiTest(390, 800) {
        models.arrive(group)
        val state = TextFieldState()
        var floats by mutableStateOf(true)
        setContent {
            TestHost(graph()) {
                val field = rememberSpokenField(remember { state }, floats)
                Column {
                    VoiceButton(field)
                    if (floats) FloatingVoicePanel() else VoicePanel(field)
                }
            }
        }
        press()
        hear()
        assertEquals("good", state.text.toString())
        onNodeWithTag("voice-listening").assertExists()
        floats = false
        waitForIdle()
        onNodeWithTag("voice-listening").assertExists()
        press("voice-stop")
        waitFor { state.text.toString() == "Good evening." }
    }
}

private const val WAIT = 5_000L
