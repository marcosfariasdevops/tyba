package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EpisodeBlockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeBlockPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderDefaultsSettings
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SectionContent
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** ADR 0019: the group size is a preset or a custom number from 5 to 100. */
@OptIn(ExperimentalTestApi::class)
class GroupSizeTest : UiTest() {
    private fun ComposeUiTest.chapters(lib: TestGraph) = setContent { TestHost(lib) { Column(Modifier.verticalScroll(rememberScrollState())) { ReaderDefaultsSettings(testSettingsModel(lib), SettingsSection.READER_READING) } } }
    private fun ComposeUiTest.episodes(lib: TestGraph) = setContent { TestHost(lib) { Column(Modifier.verticalScroll(rememberScrollState())) { SectionContent(testSettingsModel(lib), SettingsSection.LIBRARY, SettingsSection.LIBRARY, rememberSettingsSlots(lock = null, onJoinWatch = {})) } } }
    private fun stored(lib: TestGraph) = runBlocking { lib.prefs.pref(VolumeBlockPref).first() }

    @Test fun theChaptersRowShowsThePresetAndPickingAnotherStoresIt() = runComposeUiTest {
        val lib = testGraph()
        chapters(lib)
        onNodeWithText("10").assertExists()
        onNodeWithText("Chapters per group").performClick()
        onNodeWithTag("group-size-15").performClick()
        waitUntil { stored(lib) == 15 }
        onNodeWithText("15").assertExists()
    }

    @Test fun aCustomSizeIsStoredAndShownAsCustom() = runComposeUiTest {
        val lib = testGraph()
        chapters(lib)
        onNodeWithText("Chapters per group").performClick()
        onNodeWithTag("group-size-custom-option").performClick()
        onNodeWithTag("group-size-custom").performTextInput("42")
        onNode(hasText("Save") and hasClickAction()).assertIsEnabled().performClick()
        waitUntil { stored(lib) == 42 }
        onNodeWithText("Custom: 42").assertExists()
    }

    @Test fun aSizeOutsideFiveToOneHundredCannotBeSaved() = runComposeUiTest {
        chapters(testGraph())
        onNodeWithText("Chapters per group").performClick()
        onNodeWithTag("group-size-custom-option").performClick()
        onNodeWithTag("group-size-custom").performTextInput("4")
        onNode(hasText("Save") and hasClickAction()).assertIsNotEnabled()
        onNodeWithTag("group-size-custom").performTextReplacement("100")
        onNode(hasText("Save") and hasClickAction()).assertIsEnabled()
        onNodeWithTag("group-size-custom").performTextReplacement("101")
        onNode(hasText("Save") and hasClickAction()).assertIsNotEnabled()
    }

    @Test fun theEpisodesRowShowsTwelveAndOffersTheSeasonLengths() = runComposeUiTest {
        val lib = testGraph()
        episodes(lib)
        onNodeWithText("12").assertExists()
        onNodeWithText("Episodes per group").performClick()
        listOf(12, 13, 24, 26).forEach { onNodeWithTag("group-size-$it").assertExists() }
        onNodeWithTag("group-size-24").performClick()
        waitUntil { runBlocking { lib.prefs.pref(EpisodeBlockPref).first() } == 24 }
        assertEquals(10, stored(lib))
    }
}
