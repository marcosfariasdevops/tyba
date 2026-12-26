package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SuggestionEvidence
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** The suggested links arrive after the list (docs/ui.md): their entry opens the list, and never moves it once the person pressed or scrolled it. */
@OptIn(ExperimentalTestApi::class)
class SuggestedLinksPlaceTest : UiTest() {
    private val follows = (100..179).map { Subscription("rss", "https://h/$it", "Channel $it") }
    private val graph = testGraph(testDatabase())
    private val found = MutableSharedFlow<List<LinkSuggestion>>(replay = 1)

    private var viewModel: SubscriptionsViewModel? = null

    private fun ComposeUiTest.show() {
        runBlocking { graph.db.subscriptions().insertIgnore(follows) }
        setContent { TestHost(graph, shell = testShell()) { SubscriptionsScreen({}, {}, viewModel = remember { testSubscriptionsViewModel(graph, mediaLinks = suggesting(graph, found)).also { viewModel = it } }) } }
        waitUntilAtLeastOneExists(hasText("Channel 100"), timeoutMillis = 30_000)
    }

    private fun ComposeUiTest.suggest() {
        found.tryEmit(listOf(LinkSuggestion(follows[0], follows[1], SuggestionEvidence.SimilarTitles(null))))
        waitUntil(timeoutMillis = 30_000) { viewModel?.uiState?.value?.suggestions != null }
        waitForIdle()
    }

    private fun ComposeUiTest.topOf(name: String) = onNodeWithText(name).fetchSemanticsNode().boundsInRoot.top

    @Test fun theEntryOpensAListNobodyTouched() = runComposeUiTest(390, 800) {
        show()
        suggest()
        onNodeWithTag("suggested-links").assertIsDisplayed()
    }

    @Test fun aPressedListStaysAndTheEntryWaitsAboveIt() = runComposeUiTest(390, 800) {
        show()
        val before = topOf("Channel 100")
        onNodeWithText("Channel 100").performTouchInput {
            down(center)
            cancel()
        }
        suggest()
        assertEquals(before, topOf("Channel 100"))
        onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        onNodeWithTag("suggested-links").assertIsDisplayed()
    }

    @Test fun aListScrolledAwayAndBackStays() = runComposeUiTest(390, 800) {
        show()
        // why: moved with no press on it, as a wheel, a key or the scrollbar does
        onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Channel 150"))
        waitForIdle()
        onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        val before = topOf("Channel 100")
        suggest()
        assertEquals(before, topOf("Channel 100"))
    }

    @Test fun aListScrolledDownStays() = runComposeUiTest(390, 800) {
        show()
        onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Channel 150"))
        val before = topOf("Channel 150")
        suggest()
        assertEquals(before, topOf("Channel 150"))
        onNodeWithTag("suggested-links").assertDoesNotExist()
    }
}
