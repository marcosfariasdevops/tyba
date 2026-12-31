package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_section_data
import io.gitlab.marcosfariasdev.tyba.uicore.resources.help_for
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** Escape closes the desktop's rich help tooltip ([HelpButtonTest] covers the rest of the help button). */
// why: on Android the tooltip's popup window closes on Escape in its View's key dispatch, which the test's key input, sent to Compose's
// focus system, never reaches; the desktop popup takes the key through Compose, so this check runs on the JVM only
@OptIn(ExperimentalTestApi::class)
class HelpTooltipEscapeTest {
    @Test fun escapeClosesTheRichTooltip() = runComposeUiTest {
        setContent { TestHost(testGraph(), shell = testShell(expanded = true), desktop = true) { SettingsScreen(SettingsSection.THIS_DEVICE, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        val label = runBlocking { getString(CoreRes.string.help_for, getString(CoreRes.string.devices_section_data)) }
        onNodeWithContentDescription(label).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(isRoot()).onLast().performKeyInput { pressKey(Key.Escape) }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isEmpty() }
    }
}
