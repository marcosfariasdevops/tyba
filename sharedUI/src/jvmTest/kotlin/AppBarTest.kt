package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryScreen
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/** docs/ui.md: History's search filters in place, and a titled detail page has the flexible bar. */
@OptIn(ExperimentalTestApi::class)
class AppBarTest {
    private fun item(id: String, title: String) = PlayItem("a", id, ContentType.VIDEO, title, "u", "c", "n", durationSeconds = 100)
    private fun card(name: String) = hasContentDescription(name, substring = true) and hasClickAction()

    @Test fun historySearchFiltersTheListAsYouType() = runComposeUiTest {
        val library = testLibrary()
        runBlocking {
            library.history.recordProgress(item("1", "Gardening basics"), 10_000, 100_000, live = false)
            library.history.recordProgress(item("2", "Rust compiler tour"), 10_000, 100_000, live = false)
        }
        setContent { TestHost(library, shell = testShell(expanded = true)) { HistoryScreen(library, {}, 800.dp, SectionBar("History", null), testHistoryViewModel(library)) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Gardening")).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasSetTextAction()).onLast().performTextInput("rust")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Gardening")).fetchSemanticsNodes().isEmpty() }
        onNode(card("Rust compiler")).assertExists()
        onAllNodes(hasSetTextAction()).onLast().performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Escape) }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Gardening")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun theFlexibleBarShowsTheTitleAndKeepsItWhenTheContentScrolls() = runComposeUiTest {
        val library = testLibrary()
        val title = "A rather long playlist title that needs a second line"
        setContent {
            TestHost(library) {
                val scroll = rememberBarScroll(BarKind.Medium)
                Column(Modifier.fillMaxSize().barScroll(scroll)) {
                    AppBar(title, onBack = {}, scroll = scroll, flexible = true)
                    LazyColumn(Modifier.fillMaxSize()) { items(60) { Text("row $it", Modifier.height(48.dp)) } }
                }
            }
        }
        waitForIdle()
        assertTrue(onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty())
        onNode(hasScrollAction()).performTouchInput { swipeUp() }
        waitForIdle()
        assertTrue(onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty())
    }
}
