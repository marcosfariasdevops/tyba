package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** Browse's search on a real compact window (a full-screen search view) and a medium one (a docked dropdown). */
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class BrowseSearchTest : UiTest() {
    private val a = BrowseSource("a", null, "Alpha", null, setOf(Capability.SEARCH))
    private val b = BrowseSource("b", null, "Beta", null, setOf(Capability.SEARCH))
    private val submitted = mutableStateListOf<String>()
    private val went = mutableStateListOf<String>()
    private val asked = mutableStateListOf<Pair<String?, String>>()

    private fun ComposeUiTest.browse(shell: Shell): SearchField {
        val graph = testGraph()
        runBlocking { graph.browse.recordSearch("cats") }
        lateinit var session: SearchField
        setContent {
            TestHost(graph, shell = shell) {
                session = remember { testBrowseViewModel(graph).field }
                val keys = listOf("a", "b")
                val rows = listOf(a, b).map { SourceRow(it.key, it.name) }
                Column {
                    BrowseSearchBar(
                        session,
                        rememberSearchBarState(),
                        "Search all sources",
                        keys,
                        onQuery = {
                            session.onType(it, "!", mapOf("a" to "al", "b" to "be"), keys, keys)
                            if (matchingSources(it, rows).isNotEmpty()) session.highlighted = 0
                        },
                        onSubmit = {
                            submitted += it
                            session.submit(it)
                        },
                        places = SearchPlaces(matchingSources(session.query, rows), searchPlaces(null, emptyList(), rows), emptyMap(), { went += it }) { source, q -> asked += source to q },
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

    @Test fun onACompactWindowSearchOpensFullScreenAndBackClosesIt() = runComposeUiTest(400, 800) {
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

    @Test fun onACompactWindowPickingAPastSearchRunsItAndClosesTheView() = runComposeUiTest(400, 800) {
        val session = browse(testShell())
        openSearch()
        onNodeWithText("cats").performClick()
        waitForIdle()
        assertEquals(listOf("cats"), submitted.toList())
        assertEquals("cats", session.query)
        assertEquals(false, showing(hasContentDescription("Close search")))
    }

    @Test fun onAMediumWindowSearchOpensADockedDropdownWithThePastSearches() = runComposeUiTest(1000, 800) {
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

    @Test fun theDockedDropdownIsAsWideAsTheBarItCovers() = runComposeUiTest(1000, 800) {
        browse(testShell(rail = true))
        val bar = onNode(hasSetTextAction()).getBoundsInRoot()
        openSearch()
        val fields = onAllNodes(hasSetTextAction())
        val widths = fields.fetchSemanticsNodes().indices.map { fields[it].getBoundsInRoot().width }
        assertEquals(List(2) { bar.width }, widths)
    }

    @Test fun closingWithoutSearchingPutsTheFieldBackToTheLastSearch() = runComposeUiTest(1000, 800) {
        val session = browse(testShell(rail = true))
        openSearch()
        onAllSetText().performTextInput("dogs")
        waitForIdle()
        assertEquals("dogs", session.query)
        onAllSetText().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals("", session.query)
    }

    @Test fun enterGoesToTheSourceWhoseNameIsTyped() = runComposeUiTest(1000, 800) {
        val session = browse(testShell(rail = true))
        openSearch()
        onAllSetText().performTextInput("al")
        waitForIdle()
        onNodeWithText("Go to source").assertExists()
        onAllSetText().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("a"), went.toList())
        assertEquals(emptyList(), submitted.toList())
        assertEquals("", session.query)
    }

    @Test fun enterSearchesTheTextThatNamesNoSource() = runComposeUiTest(1000, 800) {
        browse(testShell(rail = true))
        openSearch()
        onAllSetText().performTextInput("dogs")
        waitForIdle()
        assertEquals(false, showing(hasText("Go to source")))
        onAllSetText().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("dogs"), submitted.toList())
        assertEquals(emptyList(), went.toList())
    }

    @Test fun theArrowsLeaveTheMatchedSourceToSearchTheTextInstead() = runComposeUiTest(1000, 800) {
        browse(testShell(rail = true))
        openSearch()
        onAllSetText().performTextInput("al")
        waitForIdle()
        onAllSetText().performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionDown)
            pressKey(Key.Enter)
        }
        waitForIdle()
        // why: the match, then all sources, then the first source
        assertEquals(listOf<Pair<String?, String>>("a" to "al"), asked.toList())
    }

    @Test fun upFromTheMatchedSourceLeavesEnterToTheSearch() = runComposeUiTest(1000, 800) {
        browse(testShell(rail = true))
        openSearch()
        onAllSetText().performTextInput("al")
        waitForIdle()
        onAllSetText().performKeyInput {
            pressKey(Key.DirectionUp)
            pressKey(Key.Enter)
        }
        waitForIdle()
        assertEquals(listOf("al"), submitted.toList())
    }

    @Test fun theTextIsSearchedInEverySourceOrInOne() = runComposeUiTest(400, 800) {
        browse(testShell())
        openSearch()
        assertEquals(false, showing(hasText("All sources")))
        onAllSetText().performTextInput("dogs")
        waitForIdle()
        onNodeWithText("Search “dogs” in").assertExists()
        onNodeWithText("All sources").performClick()
        waitForIdle()
        assertEquals(listOf<Pair<String?, String>>(null to "dogs"), asked.toList())
        openSearch()
        onAllSetText().performTextInput("dogs")
        waitForIdle()
        onNodeWithText("Beta").performClick()
        waitForIdle()
        assertEquals("b" to "dogs", asked.last())
    }

    @Test fun theFieldSaysWhereItSearches() = runComposeUiTest(1000, 800) {
        browse(testShell(rail = true))
        assertEquals(true, showing(hasText("Search all sources")))
    }

    private fun ComposeUiTest.showing(m: androidx.compose.ui.test.SemanticsMatcher) = onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.onAllSetText() = onAllNodes(hasSetTextAction()).let { it[it.fetchSemanticsNodes().lastIndex] }
}
