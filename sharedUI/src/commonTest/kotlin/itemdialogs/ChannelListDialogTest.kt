package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Post
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.channels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.PostCard
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_rss
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #577: the channel list dialog, multi-channel cards/menus, posts, and unsubscribe confirmation. */
@OptIn(ExperimentalTestApi::class)
class ChannelListDialogTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    @Test fun listsEachChannelAndOpensTheTappedOne() = runComposeUiTest(1000, 800) {
        val graph = testGraph(testDatabase())
        val stack = NavState()
        setContent {
            TestHost(graph, shell = testShell(expanded = true, stack = stack)) {
                ChannelListScreen(listOf(ChannelTarget("rss", CreatorRef("a", "Alpha")), ChannelTarget("rss", CreatorRef("b", "Beta"))), onDismiss = {})
            }
        }
        waitUntil { onAllNodesWithText("Alpha").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Beta").assertExists()
        onNodeWithText("Alpha").performClick()
        waitUntil { stack.channels.isNotEmpty() }
        assertEquals("a", stack.channels.single().creatorId)
    }

    @Test fun anItemWithOneChannelOpensItsPageInsteadOfTheList() = runComposeUiTest(1000, 800) {
        val graph = testGraph(testDatabase())
        val stack = NavState()
        var dismissed = false
        setContent {
            TestHost(graph, shell = testShell(expanded = true, stack = stack)) {
                ChannelListScreen("rss", "v1", listOf(CreatorRef("a", "Alpha")), onDismiss = { dismissed = true })
            }
        }
        waitUntil { stack.channels.isNotEmpty() }
        assertEquals("a", stack.channels.single().creatorId)
        assertTrue(dismissed)
        onNodeWithTag("channel-list-dialog").assertDoesNotExist()
    }

    @Test fun anItemWithTwoChannelsListsBoth() = runComposeUiTest(1000, 800) {
        val graph = testGraph(testDatabase())
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                ChannelListScreen("rss", "v1", listOf(CreatorRef("a", "Alpha"), CreatorRef("b", "Beta")), onDismiss = {})
            }
        }
        waitUntil { onAllNodesWithTag("channel-list-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Alpha").assertExists()
        onNodeWithText("Beta").assertExists()
    }

    @Test fun anItemWithNoChannelClosesTheList() = runComposeUiTest(1000, 800) {
        val graph = testGraph(testDatabase())
        var dismissed = false
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                ChannelListScreen("rss", null, emptyList(), onDismiss = { dismissed = true })
            }
        }
        waitUntil { dismissed }
        onNodeWithTag("channel-list-dialog").assertDoesNotExist()
    }

    @Test fun subscribeOpensDialogAndUnsubscribeRequiresConfirmation() = runComposeUiTest(1000, 800) {
        val graph = testGraph(testDatabase())
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                ChannelListScreen(listOf(ChannelTarget("rss", CreatorRef("a", "Alpha")), ChannelTarget("rss", CreatorRef("b", "Beta"))), onDismiss = {})
            }
        }
        waitUntil { onAllNodesWithText("Alpha").fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithText("Follow")[0].performClick()
        waitUntil { onAllNodesWithTag("subscribe-dialog").fetchSemanticsNodes().isNotEmpty() }
        onAllNodesWithText("Follow").onLast().performClick()
        waitUntil { runBlocking { graph.subscriptions.of("rss", "a").first() } != null }

        onNodeWithText("Unfollow").performClick()
        waitUntil { onAllNodesWithText("Unfollow?").fetchSemanticsNodes().isNotEmpty() }
        assertNotNull(runBlocking { graph.subscriptions.of("rss", "a").first() })
        onAllNodesWithText("Unfollow").onLast().performClick()
        waitUntil { runBlocking { graph.subscriptions.of("rss", "a").first() } == null }
        assertNull(runBlocking { graph.subscriptions.of("rss", "a").first() })
    }

    @Test fun crossSourceTargetsShowSourceBadgesAndSingleSourceOmitsThem() = runComposeUiTest(1000, 800) {
        val graph = testGraph(testDatabase())
        val rssLabel = s(CoreRes.string.source_rss)
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                ChannelListScreen(
                    listOf(ChannelTarget("rss", CreatorRef("a", "Alpha")), ChannelTarget("peertube", CreatorRef("b", "Beta"))),
                    onDismiss = {},
                )
            }
        }
        waitUntil { onAllNodesWithText("Alpha").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(rssLabel).assertExists()
        onNodeWithText("peertube").assertExists()
    }

    @Test fun singleSourceTargetsOmitSourceBadges() = runComposeUiTest(1000, 800) {
        val graph = testGraph(testDatabase())
        val rssLabel = s(CoreRes.string.source_rss)
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                ChannelListScreen(
                    listOf(ChannelTarget("rss", CreatorRef("a", "Alpha")), ChannelTarget("rss", CreatorRef("b", "Beta"))),
                    onDismiss = {},
                )
            }
        }
        waitUntil { onAllNodesWithText("Alpha").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(rssLabel).assertDoesNotExist()
    }

    @Test fun mediaCardAndItemMenuOpenChannelListForLinkedCopies() = runComposeUiTest(1000, 800) {
        val graph = testGraph(testDatabase())
        val item = PlayItem("rss", "v1", ContentType.VIDEO, "Collab video", "https://e/v1", creatorId = "a", creatorName = "Alpha")
        val copy = FeedItem("peertube", "v2", "b", "Beta", ContentType.VIDEO, "Collab video", "https://p/v2", fetchedAtMillis = 1L)
        val copies = listOf(copy)
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                MediaCard(MediaItemUi(item), remember { testItemActions(graph).menuEvents() }, {}, meta = creatorLine(item, copies), copies = copies)
            }
        }
        val card = onNode(hasContentDescription("Alpha & Beta", substring = true))
        card.assertExists()
        val channelAction = card.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == s(CoreRes.string.channel_open) }
        runOnUiThread { channelAction.action() }
        waitUntil { onAllNodesWithTag("channel-list-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Alpha").assertExists()
        onNodeWithText("Beta").assertExists()
        onNodeWithText(s(CoreRes.string.common_done)).performClick()
        waitUntil { onAllNodesWithTag("channel-list-dialog").fetchSemanticsNodes().isEmpty() }

        onNodeWithContentDescription(s(CoreRes.string.common_more)).performClick()
        waitUntil { onAllNodesWithText("Alpha & Beta").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(s(CoreRes.string.channel_open)).performScrollTo().performClick()
        waitUntil { onAllNodesWithTag("channel-list-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("channel-list-dialog").assertExists()
    }

    @Test fun postCardWithMultipleCreatorsOpensChannelListDialog() = runComposeUiTest(1000, 800) {
        val graph = testGraph(testDatabase())
        val post = Post(
            id = "p1",
            url = "https://e/p1",
            creator = CreatorRef("a", "Alpha"),
            creators = listOf(CreatorRef("a", "Alpha"), CreatorRef("b", "Beta")),
            text = "Hello",
        )
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                PostCard(post, "rss", remember { testItemActions(graph).menuEvents() }, remember { testLinkEvents(graph) }, {})
            }
        }
        waitUntil { onAllNodesWithText("Alpha & Beta").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Alpha & Beta").performClick()
        waitUntil { onAllNodesWithTag("channel-list-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Alpha").assertExists()
        onNodeWithText("Beta").assertExists()
    }
}
