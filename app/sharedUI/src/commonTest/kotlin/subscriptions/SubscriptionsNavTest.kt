package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_feed_no_sources_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_browse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_library
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_subscriptions
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class SubscriptionsNavTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.openSubscriptions() {
        onAllNodes(hasContentDescription(s(CoreRes.string.nav_subscriptions)) and hasClickAction()).onFirst().performClick()
    }

    private fun ComposeUiTest.onFeed() = waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(s(Res.string.empty_feed_no_sources_title)).fetchSemanticsNodes().isNotEmpty() }

    @Test fun threeDestinationsAndSubscriptionsOpensFromTheFeedAndBackReturns() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestApp(graph, testPlayerUi(graph)) }
        onFeed()
        listOf(CoreRes.string.nav_feed, Res.string.nav_library, Res.string.nav_browse).forEach { onAllNodesWithText(s(it)).onFirst().assertExists() }
        onAllNodes(hasText(s(CoreRes.string.nav_subscriptions)) and hasClickAction()).assertCountEquals(0)
        openSubscriptions()
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
        onFeed()
    }

    @Test fun reselectingFeedFromSubscriptionsReturnsToTheFeed() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestApp(graph, testPlayerUi(graph)) }
        onFeed()
        openSubscriptions()
        onAllNodes(hasText(s(CoreRes.string.nav_feed)) and hasClickAction()).onFirst().performClick()
        onFeed()
    }
}
