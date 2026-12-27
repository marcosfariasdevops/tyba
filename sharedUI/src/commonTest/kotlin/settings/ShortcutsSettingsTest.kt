package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.KeyCombo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.ShortcutsDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ShortcutsSettingsTest : UiTest() {
    private fun androidx.compose.ui.test.ComposeUiTest.show(graph: TestGraph) = setContent { TestHost(graph, desktop = true, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.SHORTCUTS, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }

    private fun TestGraph.keymap() = runBlocking { prefs.pref(ShortcutsPref).first() }

    private fun androidx.compose.ui.test.ComposeUiTest.pressInRecorder(key: Key, ctrl: Boolean = false) {
        onNodeWithTag("key-recorder").performKeyInput {
            if (ctrl) keyDown(Key.CtrlLeft)
            pressKey(key)
            if (ctrl) keyUp(Key.CtrlLeft)
        }
        waitForIdle()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.record(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("key-recorder").assertExists()
    }

    @Test fun onlyTheDesktopListsTheCategory() {
        assertTrue(SettingsSection.SHORTCUTS.desktopOnly)
        assertEquals(listOf(SettingsSection.SHORTCUTS), SettingsSection.entries.filter { it.desktopOnly })
        assertFalse(Setting.shortcutsResetAll.shownOn(desktop = false))
    }

    @Test fun theAddBoxIsAButtonWithAFullTouchTarget() = runComposeUiTest(1100, 900) {
        show(testGraph())
        onNodeWithTag("key-add-Quit").performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
    }

    @Test fun listsEveryActionUnderItsGroupWithItsKeys() = runComposeUiTest(1100, 900) {
        show(testGraph())
        // why: "App" and "Playback" are also category names in the side list, so a heading is found by being among the matches
        for (name in listOf("App", "Navigation", "Windows", "Playback", "Seeking", "View")) check(onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty()) { name }
        onNodeWithText("Quit").assertExists()
        onNodeWithTag("key-Quit-0").assertExists()
        onNodeWithText("Reset all shortcuts").assertExists()
    }

    @Test fun recordingAKeyReplacesItAndTheRowCanBeReset() = runComposeUiTest(1100, 900) {
        val graph = testGraph()
        show(graph)
        record("key-Quit-0")
        pressInRecorder(Key.X, ctrl = true)
        waitUntil { graph.keymap().keys(Shortcut.Quit) == listOf(KeyCombo("x", ctrl = true)) }
        onNodeWithText("Default: Ctrl+Q").assertExists()
        onNodeWithText("Reset all shortcuts").performScrollTo().performClick()
        waitUntil { graph.keymap() == Keymap.Default }
    }

    @Test fun escCancelsAndBackspaceRemovesTheKey() = runComposeUiTest(1100, 900) {
        val graph = testGraph()
        show(graph)
        record("key-ToggleMute-0")
        pressInRecorder(Key.Escape)
        onNodeWithTag("key-recorder").assertDoesNotExist()
        assertEquals(Keymap.Default, graph.keymap())
        record("key-ToggleMute-0")
        pressInRecorder(Key.Backspace)
        waitUntil { graph.keymap().keys(Shortcut.ToggleMute).isEmpty() }
    }

    @Test fun plusAddsASecondKey() = runComposeUiTest(1100, 900) {
        val graph = testGraph()
        show(graph)
        record("key-add-ToggleMute")
        pressInRecorder(Key.N)
        waitUntil { graph.keymap().keys(Shortcut.ToggleMute) == listOf(KeyCombo("m"), KeyCombo("n")) }
    }

    @Test fun aDigitAndANumberPadKeyKeepTheirNumbers() = runComposeUiTest(1100, 900) {
        val graph = testGraph()
        show(graph)
        record("key-add-Quit")
        pressInRecorder(Key.Nine, ctrl = true)
        waitUntil { KeyCombo("9", ctrl = true) in graph.keymap().keys(Shortcut.Quit) }
        record("key-add-ToggleMute")
        pressInRecorder(Key.NumPad8, ctrl = true)
        waitUntil { KeyCombo("8", ctrl = true) in graph.keymap().keys(Shortcut.ToggleMute) }
    }

    @Test fun aKeyInUseNamesItsOwnerAndReplaceMovesIt() = runComposeUiTest(1100, 900) {
        val graph = testGraph()
        show(graph)
        record("key-add-GoFeed")
        pressInRecorder(Key.Q, ctrl = true)
        onNodeWithTag("shortcut-refusal").assertExists()
        onNodeWithText("Ctrl+Q already does “Quit”.").assertExists()
        assertEquals(Keymap.Default, graph.keymap())
        onNodeWithText("Replace").performScrollTo().performClick()
        waitUntil { graph.keymap().keys(Shortcut.Quit).isEmpty() }
        assertEquals(listOf(KeyCombo("1", ctrl = true), KeyCombo("q", ctrl = true)), graph.keymap().keys(Shortcut.GoFeed))
    }

    @Test fun aFixedKeyCannotBeTakenAndAnAppActionNeedsAModifier() = runComposeUiTest(1100, 900) {
        val graph = testGraph()
        show(graph)
        record("key-add-ToggleMute")
        pressInRecorder(Key.K, ctrl = true)
        onNodeWithText("Ctrl+K belongs to “Search” and cannot be changed.").assertExists()
        onAllNodesWithText("Replace").assertCountEquals(0)
        onNodeWithText("Cancel").performClick()
        record("key-add-Quit")
        pressInRecorder(Key.X)
        onNodeWithText("App shortcuts need Ctrl or Alt, or a function key.").assertExists()
        assertEquals(Keymap.Default, graph.keymap())
    }

    @Test fun theHelpDialogShowsTheKeysInEffect() = runComposeUiTest(1000, 900) {
        val moved = Keymap.Default.replace(Shortcut.Quit, 0, KeyCombo("x", ctrl = true))
        setContent { TestHost(testGraph(), desktop = true) { ShortcutsDialog(moved) {} } }
        waitForIdle()
        onNodeWithText("Ctrl+X").assertExists()
        onAllNodesWithText("Ctrl+Q").assertCountEquals(0)
    }
}
