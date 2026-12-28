package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val BAR = "side-list-scrollbar"

/** The scrollbar of a side list stands in a gutter of its own, clear of the list's cards (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class SideListScrollbarTest : UiTest() {
    // why: short enough that the categories do not all fit, so the bar draws
    private fun ComposeUiTest.showSettings() = setContent {
        TestHost(testGraph(), shell = testShell(expanded = true), desktop = true) {
            SettingsScreen(SettingsSection.THEME, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
        }
    }

    private fun ComposeUiTest.bar(): Rect = onNodeWithTag(BAR).fetchSemanticsNode().boundsInRoot

    @Test fun theBarStandsClearOfTheCards() = runComposeUiTest(1280, 500) {
        showSettings()
        waitForIdle()

        val card = onNodeWithText("Playback", substring = true).fetchSemanticsNode().boundsInRoot
        val bar = bar()

        assertEquals(4f, bar.width)
        assertTrue(bar.left - card.right >= 4f, "bar at ${bar.left}, card ends at ${card.right}")
    }

    @Test fun theBarThickensUnderThePointer() = runComposeUiTest(1280, 500) {
        showSettings()
        waitForIdle()

        onNodeWithTag(BAR).performMouseInput { moveTo(center) }
        waitForIdle()

        val card = onNodeWithText("Playback", substring = true).fetchSemanticsNode().boundsInRoot
        assertEquals(8f, bar().width)
        assertTrue(bar().left - card.right >= 4f)
    }
}
