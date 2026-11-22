package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class HelpButtonTest {
    private fun str(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun ComposeUiTest.devices(desktop: Boolean) {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true), desktop = desktop) { SettingsScreen(library, SettingsSection.THIS_DEVICE, {}, null) } }
    }

    @Test fun theSyncSectionsHelpOpensAPopoverOnTheDesktop() = runComposeUiTest {
        devices(desktop = true)
        val label = str(Res.string.help_for, str(Res.string.devices_section_data))
        onNodeWithTag("help-text").assertDoesNotExist()
        onNodeWithContentDescription(label).performScrollTo().performClick()
        onNodeWithTag("help-text").assertExists()
        val help = str(Res.string.sync_help)
        assertTrue("\n\n" in help)
        onNodeWithText(help).assertExists()
    }

    @Test fun theSyncSectionsHelpOpensASheetWithItsTitleElsewhere() = runComposeUiTest {
        devices(desktop = false)
        onNodeWithContentDescription(str(Res.string.help_for, str(Res.string.devices_section_data))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(str(Res.string.sync_help)).assertExists()
        onAllNodesWithText(str(Res.string.devices_section_data)).assertCountEquals(2)
    }

    @Test fun theSyncNoteIsNoLongerUnderTheChips() = runComposeUiTest {
        devices(desktop = true)
        onAllNodesWithText(str(Res.string.sync_help)).assertCountEquals(0)
    }
}
