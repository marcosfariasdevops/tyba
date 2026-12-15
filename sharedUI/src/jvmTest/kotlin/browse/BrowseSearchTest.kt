package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Browse's search on a real compact window (a full-screen search view) and a medium one (a docked dropdown). */
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class BrowseSearchTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private val a = BrowseSource("a", null, "Alpha", null, setOf(Capability.SEARCH))
    private val b = BrowseSource("b", null, "Beta", null, setOf(Capability.SEARCH))
    private val submitted = mutableStateListOf<String>()

    private fun ComposeUiTest.browse(shell: Shell): SearchField {
        val graph = testGraph()
        runBlocking { graph.browse.recordSearch("cats") }
        lateinit var session: SearchField
        setContent {
            TestHost(graph, shell = shell) {
                session = remember { testBrowseViewModel(graph).field }
                val keys = listOf("a", "b")
                Column {
                    BrowseSearchBar(
                        session,
                        rememberSearchBarState(),
                        "Search all sources",
                        keys,
                        onQuery = { session.onType(it, "!", mapOf("a" to "al", "b" to "be"), keys, keys) },
                        onSubmit = {
                            submitted += it
                            session.submit(it)
                        },
                    )
                }
            }
        }
        waitForIdle()
        return session
    }

    private fun ComposeUiTest.openSearch() {
        onNodeWithContentDescription("Search").performClick()
        waitForIdle()
    }

    @Test fun onACompactWindowSearchOpensFullScreenAndBackClosesIt() = runDesktopComposeUiTest(400, 800) {
        browse(testShell())
        assertEquals(false, showing(hasContentDescription("Close search")))
        openSearch()
        assertEquals(true, showing(hasContentDescription("Close search")))
        assertEquals(true, showing(hasText("cats")))
        onAllSetText().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(false, showing(hasContentDescription("Close search")))
        assertEquals(false, showing(hasText("cats")))
    }

    @Test fun onACompactWindowPickingAPastSearchRunsItAndClosesTheView() = runDesktopComposeUiTest(400, 800) {
        val session = browse(testShell())
        openSearch()
        onNodeWithText("cats").performClick()
        waitForIdle()
        assertEquals(listOf("cats"), submitted.toList())
        assertEquals("cats", session.query)
        assertEquals(false, showing(hasContentDescription("Close search")))
    }

    @Test fun onAMediumWindowSearchOpensADockedDropdownWithThePastSearches() = runDesktopComposeUiTest(1000, 800) {
        browse(testShell(rail = true))
        openSearch()
        assertEquals(true, showing(hasText("cats")))
        // why: a docked dropdown has no back arrow, the bar keeps its place
        assertEquals(false, showing(hasContentDescription("Close search")))
        onNodeWithText("cats").performClick()
        waitForIdle()
        assertEquals(listOf("cats"), submitted.toList())
        assertEquals(false, showing(hasContentDescription("Remove cats from search history")))
    }

    @Test fun closingWithoutSearchingPutsTheFieldBackToTheLastSearch() = runDesktopComposeUiTest(1000, 800) {
        val session = browse(testShell(rail = true))
        openSearch()
        onAllSetText().performTextInput("dogs")
        waitForIdle()
        assertEquals("dogs", session.query)
        onAllSetText().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals("", session.query)
    }

    @Test fun theFieldSaysWhereItSearches() = runDesktopComposeUiTest(1000, 800) {
        browse(testShell(rail = true))
        assertEquals(true, showing(hasText("Search all sources")))
    }

    private fun ComposeUiTest.showing(m: androidx.compose.ui.test.SemanticsMatcher) = onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.onAllSetText() = onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }
}
