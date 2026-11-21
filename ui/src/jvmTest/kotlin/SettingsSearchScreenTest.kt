package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SettingsSearchScreenTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.search(wide: Boolean, onSection: (SettingsSection?) -> Unit) {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(wide = wide)) { SettingsScreen(library, null, onSection, null) } }
        onNodeWithTag("settings-search").performTextInput("SHORTS")
    }

    @Test fun typingListsMatchingSettingsAsRowsWithTheirPlaceOnThePhone() = runComposeUiTest {
        search(wide = false) {}
        val label = "${s(Res.string.distractions_shorts)} — ${s(Res.string.distractions_title)}"
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun pickingAResultOpensItsSectionAndClearsTheSearch() = runComposeUiTest {
        var opened: SettingsSection? = null
        search(wide = true) { opened = it }
        val label = "${s(Res.string.distractions_shorts)} — ${s(Res.string.distractions_title)}"
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(label).performClick()
        assertEquals(SettingsSection.DISTRACTIONS, opened)
        onNodeWithTag("settings-search").assertTextEquals(s(Res.string.settings_search), includeEditableText = false)
    }

    @Test fun aQueryWithNoMatchSaysSo() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { SettingsScreen(library, null, {}, null) } }
        onNodeWithTag("settings-search").performTextInput("zzzz")
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(s(Res.string.settings_search_none).replace("%1\$s", "zzzz")).fetchSemanticsNodes().isNotEmpty() }
    }
}
