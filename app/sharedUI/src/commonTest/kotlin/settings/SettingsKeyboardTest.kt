package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListDetail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals

/** No screen opens the keyboard by itself (docs/ui.md): a page opened by touch takes no focus, so no field of it does. */
@OptIn(ExperimentalTestApi::class)
class SettingsKeyboardTest : UiTest() {
    private var section by mutableStateOf<SettingsSection?>(null)
    private lateinit var modes: InputModeManager

    // why: a phone is used by touch, and the test window starts as a keyboard's
    private fun ComposeUiTest.byTouch() {
        runOnIdle { modes.requestInputMode(InputMode.Touch) }
        waitForIdle()
    }

    @Test fun aPageOpenedOnAPhoneLeavesItsFieldAlone() = runComposeUiTest(400, 900) {
        var selected by mutableStateOf<String?>(null)
        setContent {
            modes = LocalInputModeManager.current
            TestHost(testGraph()) {
                ListDetail(selected, { selected = it }, "page", 320.dp, emptyList(), list = { Text("list") }) { _, _ -> OutlinedTextField("", {}) }
            }
        }
        byTouch()
        runOnIdle { selected = "page" }
        waitForIdle()
        onNode(hasSetTextAction()).assertExists()
        onNode(isFocused()).assertDoesNotExist()
    }

    private fun everyPageOfSettings(large: Boolean) = runComposeUiTest(if (large) 1300 else 400, 2400) {
        val shell = testShell(rail = large, large = large)
        setContent {
            modes = LocalInputModeManager.current
            TestHost(testGraph(), shell = shell) {
                SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
            }
        }
        byTouch()
        val taken = SettingsSection.entries.filter {
            runOnIdle { section = null }
            waitForIdle()
            runOnIdle { section = it }
            waitForIdle()
            onAllNodes(isFocused()).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(emptyList(), taken)
    }

    @Test fun noPageOfSettingsTakesTheFocusOnAPhone() = everyPageOfSettings(large = false)

    @Test fun noPageOfSettingsTakesTheFocusBesideTheList() = everyPageOfSettings(large = true)
}
