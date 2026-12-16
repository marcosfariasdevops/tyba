package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.count
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

private const val WAIT = 30_000L

/** The Subscriptions "Media links" chip: on it lists only media link rows, off it lists everything again. */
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

    @Test fun theChipHidesTheStandaloneRowsAndShowsThemAgain() = runComposeUiTest(1000, 800) {
        runBlocking {
            db.subscriptions().insertIgnore(listOf(alpha, clips, gamma))
            graph.mediaLinkRepository.newMediaLink(alpha.asMember(), clips.asMember())
        }
        setContent { TestHost(graph, shell = testShell()) { SubscriptionsScreen({}, {}, viewModel = testSubscriptionsViewModel(graph)) } }
        await(1, "link-row", "link-cell")
        await(1, "channel-row", "channel-cell")
        waitUntil(timeoutMillis = WAIT) { count("subs-filter-links") == 1 }
        onNodeWithTag("subs-filter-links").performClick()
        await(0, "channel-row", "channel-cell")
        await(1, "link-row", "link-cell")
        onNodeWithTag("subs-filter-links").performClick()
        await(1, "channel-row", "channel-cell")
    }

    @Test fun withoutAMediaLinkThereIsNoChip() = runComposeUiTest(1000, 800) {
        runBlocking { db.subscriptions().insertIgnore(listOf(alpha, gamma)) }
        setContent { TestHost(graph, shell = testShell()) { SubscriptionsScreen({}, {}, viewModel = testSubscriptionsViewModel(graph)) } }
        await(2, "channel-row", "channel-cell")
        waitForIdle()
        check(count("subs-filter-links") == 0)
    }
}
