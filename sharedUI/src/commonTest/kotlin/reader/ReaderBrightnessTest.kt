package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ReaderBrightnessTest : UiTest() {
    private val chapter = PlayItem("s", "c1", ContentType.COMIC, "Chapter 1", "u", entry = EntryRef("w", "Work"))

    /** A screen whose brightness and shown state a test reads back, like the Android one. */
    private class ScreenLevels(var screen: Float = 0.6f) : Levels {
        val calls = mutableListOf<String>()
        override val offersSystem = true
        override fun brightness(system: Boolean) = screen
        override fun setBrightness(level: Float, system: Boolean) {
            screen = level
            calls += "set $level system=$system"
        }
        override fun playerShown(shown: Boolean, system: Boolean) {
            calls += "shown $shown system=$system"
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.setLevel(tag: String, level: Float) {
        onNodeWithTag(tag).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { val _ = it(level) }
    }

    @Test fun theDisplayTabHasABrightnessSliderThatStartsAtTheScreensLevelAndSetsItAppOnly() = runComposeUiTest {
        val levels = ScreenLevels()
        val graph = testGraph()
        setContent { TestHost(graph, levels = levels) { ReaderSettings(graph.prefs, levels, chapter, ReadingMode.PAGED_LTR, overridden = false, onUseDefaults = {}, onShowZones = {}) {} } }
        onNodeWithTag("reader-tab-DISPLAY").performClick()
        onNodeWithText("Brightness").performScrollTo().assertExists()
        setLevel("reader-brightness", 0.3f)
        assertEquals(listOf("set 0.3 system=false"), levels.calls)
    }

    @Test fun theSliderFollowsTheUsersChoiceOfTheSystemsBrightness() = runComposeUiTest {
        val levels = ScreenLevels()
        val graph = testGraph()
        runBlocking { graph.prefs.set(SystemBrightnessPref, true) }
        setContent { TestHost(graph, levels = levels) { ReaderSettings(graph.prefs, levels, chapter, ReadingMode.PAGED_LTR, overridden = false, onUseDefaults = {}, onShowZones = {}) {} } }
        onNodeWithTag("reader-tab-DISPLAY").performClick()
        setLevel("reader-brightness", 0.9f)
        assertEquals(listOf("set 0.9 system=true"), levels.calls)
    }

    @Test fun theBrightnessIsHeldWhileTheReaderShowsAndGivenBackWhenItGoes() = runComposeUiTest {
        val levels = ScreenLevels()
        var open by mutableStateOf(true)
        setContent { TestHost(testGraph(), levels = levels) { if (open) ReaderBrightness(levels, false) } }
        waitForIdle()
        assertEquals(listOf("shown true system=false"), levels.calls)
        open = false
        waitForIdle()
        assertEquals(listOf("shown true system=false", "shown false system=false"), levels.calls)
    }

    @Test fun whereTheScreenCannotChangeThePagesAreDimmedByALayerThatNeverBrightens() = runComposeUiTest {
        val levels = VideoDim()
        setContent { TestHost(testGraph(), levels = levels) { BrightnessDim(levels) } }
        waitForIdle()
        onNodeWithTag("reader-brightness-dim").assertDoesNotExist()
        levels.setBrightness(0.2f, false)
        waitForIdle()
        onNodeWithTag("reader-brightness-dim").assertExists()
        levels.setBrightness(1f, false)
        waitForIdle()
        onNodeWithTag("reader-brightness-dim").assertDoesNotExist()
    }

    @Test fun aScreenThatChangesItsOwnBrightnessNeedsNoLayer() = runComposeUiTest {
        val levels = ScreenLevels(0.1f)
        setContent { TestHost(testGraph(), levels = levels) { BrightnessDim(levels) } }
        waitForIdle()
        onNodeWithTag("reader-brightness-dim").assertDoesNotExist()
    }
}
