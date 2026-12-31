package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.navigation3.runtime.NavKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TelegramAccountRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TelegramChannelsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.FeedScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.FailedSubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testChannelViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testFailedSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SOURCE = "@absent"
private val ROUTE = ChannelRoute(SOURCE, "1", "Harbor Clips")

private class Absent(override val kind: SourceErrorKind) :
    IOException("not set up"),
    BuiltInFailure,
    BuiltInSources {
    override val id: String = SOURCE
    override val sources: Flow<List<BrowseSource>> = flowOf(emptyList())
    override suspend fun open(sourceId: String?): ExtensionRuntime? = null
    override val lacks: Flow<(creatorId: String?) -> IOException?> = flowOf { this }
}

/** #1635: channels followed on another device show what this one lacks, and where to set it up. */
@OptIn(ExperimentalTestApi::class)
class FollowedWithoutTelegramTest : UiTest() {
    private fun graphLacking(kind: SourceErrorKind) = testGraph(builtInSources = listOf(Absent(kind))).also { graph ->
        runBlocking {
            graph.db.subscriptions().upsert(Subscription(SOURCE, "1", "Harbor Clips"))
            graph.db.subscriptions().upsert(Subscription(SOURCE, "2", "Paper Press"))
            graph.feed.refresh(RefreshMode.ALL)
        }
    }

    private fun ComposeUiTest.opens(page: NavKey, button: String, stack: NavState) {
        onAllNodesWithText(button)[0].performClick()
        waitForIdle()
        assertEquals(page, stack.top)
    }

    @Test
    fun theFeedSaysItOnceForAllItsChannels() = runComposeUiTest {
        val graph = graphLacking(SourceErrorKind.ACCOUNT)
        val stack = NavState()
        setContent { TestHost(graph, shell = testShell(stack = stack)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-setup-$SOURCE"))
        assertEquals(1, onAllNodesWithTag("feed-setup-$SOURCE").fetchSemanticsNodes().size)
        onNodeWithText("Telegram is not connected on this device.").assertExists()
        opens(TelegramAccountRoute, "Connect Telegram", stack)
    }

    @Test
    fun theChannelsPageShowsWhatIsStoredAndTheWayToTheSetUp() = runComposeUiTest {
        val graph = graphLacking(SourceErrorKind.NOT_CHOSEN)
        val stack = NavState()
        setContent { TestHost(graph, shell = testShell(stack = stack)) { ChannelScreen(ROUTE, {}, onView = {}, onBack = {}, onOpenPlaylist = {}, viewModel = remember { testChannelViewModel(graph, ROUTE) }) } }
        waitUntilAtLeastOneExists(hasText("Choose on this device the Telegram channels to see here."))
        opens(TelegramChannelsRoute, "Choose channels", stack)
    }

    @Test
    fun itIsNotAmongTheFailedOnes() = runComposeUiTest {
        val graph = graphLacking(SourceErrorKind.ACCOUNT)
        setContent { TestHost(graph) { FailedSubscriptionsScreen({}, testFailedSubscriptionsViewModel(graph)) } }
        waitUntilAtLeastOneExists(hasText("All subscriptions updated fine."))
        onNodeWithTag("failed-row").assertDoesNotExist()
    }
}
