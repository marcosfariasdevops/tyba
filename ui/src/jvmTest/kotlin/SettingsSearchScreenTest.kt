package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SettingsSearchScreenTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    /** [narrow]: a phone-width screen, where the bar holds a search action that turns into the field. */
    private fun ComposeUiTest.search(wide: Boolean, narrow: Boolean, query: String = "SHORTS", onSection: (SettingsSection?) -> Unit = {}) {
        val library = testLibrary()
        setContent {
            TestHost(library, shell = testShell(expanded = wide)) {
                Box(if (narrow) Modifier.width(360.dp) else Modifier) { SettingsScreen(library, null, onSection, null) }
            }
        }
        if (narrow) {
            onAllNodesWithTag("settings-search").assertCountEquals(0)
            onNodeWithContentDescription(s(Res.string.settings_search)).performClick()
            waitForIdle()
            onNodeWithTag("settings-search").assertIsFocused()
        }
        onNodeWithTag("settings-search").performTextInput(query)
    }

    private val shortsLabel get() = "${s(Res.string.distractions_shorts)} — ${s(Res.string.distractions_title)}"

    @Test fun onAPhoneTheSearchActionOpensAFocusedFieldThatListsMatchesWithTheirPlace() = runComposeUiTest {
        search(wide = false, narrow = true)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(shortsLabel).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription(s(Res.string.search_close)).performClick()
        onAllNodesWithTag("settings-search").assertCountEquals(0)
        onAllNodesWithText(shortsLabel).assertCountEquals(0)
    }

    @Test fun pickingAResultOpensItsSectionAndClearsTheSearch() = runComposeUiTest {
        var opened: SettingsSection? = null
        search(wide = true, narrow = false) { opened = it }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(shortsLabel).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(shortsLabel).performClick()
        assertEquals(SettingsSection.DISTRACTIONS, opened)
        onAllNodesWithText(shortsLabel).assertCountEquals(0)
    }

    @Test fun aQueryWithNoMatchSaysSo() = runComposeUiTest {
        search(wide = false, narrow = false, query = "zzzz")
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText(s(Res.string.settings_search_none).replace("%1\$s", "zzzz")).fetchSemanticsNodes().isNotEmpty() }
    }
}
