package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

private const val WAIT = 30_000L

/** The "Media links" status in the filters of Subscriptions: it leaves only the media link rows, and its chip gives everything back. */
@OptIn(ExperimentalTestApi::class)
class SubscriptionsLinkFilterTest : UiTest() {
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val clips = Subscription("other", "clips", "Alpha clips")
    private val gamma = Subscription("third", "g", "Gamma")
    private val db = testDatabase()
    private val graph: TestGraph = testGraph(db)

    // why: the grid or the list density decides which of the two tags a row carries
    private fun ComposeUiTest.count(vararg tags: String) = tags.sumOf { onAllNodesWithTag(it).fetchSemanticsNodes().size }
    private fun ComposeUiTest.await(count: Int, vararg tags: String) = waitUntil(timeoutMillis = WAIT) { count(*tags) == count }

    @Test fun theFilterHidesTheStandaloneRowsAndItsChipShowsThemAgain() = runComposeUiTest(1000, 800) {
        runBlocking {
            db.subscriptions().insertIgnore(listOf(alpha, clips, gamma))
            graph.mediaLinkRepository.newMediaLink(alpha.asMember(), clips.asMember())
        }
        setContent { TestHost(graph, shell = testShell()) { SubscriptionsScreen({}, {}, viewModel = testSubscriptionsViewModel(graph)) } }
        await(1, "link-row", "link-cell")
        await(1, "channel-row", "channel-cell")
        await(1, "subs-filter-action")
        onNodeWithTag("subs-filter-action").performClick()
        await(1, "subs-filter-status-LINKED-include")
        onNodeWithTag("subs-filter-status-LINKED-include").performScrollTo().performClick()
        await(1, "channel-row", "channel-cell")
        onNodeWithTag("subs-filter-apply").performClick()
        await(0, "channel-row", "channel-cell")
        await(1, "link-row", "link-cell")
        onNodeWithTag("subs-active-status-LINKED").performClick()
        await(1, "channel-row", "channel-cell")
    }

    @Test fun withoutAMediaLinkThatStatusIsNotOffered() = runComposeUiTest(1000, 800) {
        runBlocking { db.subscriptions().insertIgnore(listOf(alpha, gamma)) }
        setContent { TestHost(graph, shell = testShell()) { SubscriptionsScreen({}, {}, viewModel = testSubscriptionsViewModel(graph)) } }
        await(2, "channel-row", "channel-cell")
        await(1, "subs-filter-action")
        onNodeWithTag("subs-filter-action").performClick()
        await(1, "subs-filter-apply")
        check(count("subs-filter-status-LINKED-include") == 0)
    }
}
