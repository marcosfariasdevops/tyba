package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** A media link's page (docs/ui.md, ADR 0006): several objects on one page, each told apart by its source, with its own Follow and page, and never merged. */
@OptIn(ExperimentalTestApi::class)
class MediaLinkScreenTest : UiTest() {
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha", description = "Films about lamps.")
    private val clips = Subscription("other", "clips", "Alpha clips", description = "Lamps, but shorter.")
    private val stack = NavState()

    private fun ComposeUiTest.open(gate: ContentGate = ContentGate()): Pair<TestGraph, Long> {
        val graph = testGraph()
        val id = runBlocking {
            graph.db.subscriptions().insertIgnore(listOf(alpha, clips))
            val made = graph.mediaLinkRepository.newMediaLink(alpha.asMember(), clips.asMember())
            graph.mediaLinkRepository.renameMediaLink(made, "Lamps")
            made
        }
        setContent {
            TestHost(graph, shell = testShell(stack = stack)) {
                CompositionLocalProvider(LocalContentGate provides gate) {
                    MediaLinkScreen(MediaLinkRoute(id), {}, onBack = {}, viewModel = remember { testMediaLinkViewModel(graph, MediaLinkRoute(id)) })
                }
            }
        }
        return graph to id
    }

    private fun follows(graph: TestGraph) = runBlocking { graph.db.subscriptions().observe().first().map { it.name }.toSet() }

    private fun ComposeUiTest.openMember(n: Int) {
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("link-tab-member").fetchSemanticsNodes().size > n }
        onAllNodesWithTag("link-tab-member")[n].performClick()
        waitUntilAtLeastOneExists(hasTestTag("link-member"), 5_000)
    }

    @Test fun recentAndEveryMemberAreTabsReadWithTheirSource() = runComposeUiTest(420, 1000) {
        open()
        waitUntilAtLeastOneExists(hasTestTag("link-tab-recent"), 5_000)
        onNodeWithTag("link-tab-recent").assertIsSelected()
        onAllNodesWithTag("link-tab-member").assertCountEquals(2)
        onNode(hasTestTag("link-tab-member") and hasContentDescription("Alpha clips, Channel on other")).assertExists()
        onNodeWithText("Lamps").assertExists()
    }

    @Test fun aMemberKeepsAFollowOfItsOwn() = runComposeUiTest(420, 1000) {
        val (graph, _) = open()
        openMember(1)
        onNodeWithText("Channel on other").assertExists()
        onNodeWithTag("detail-follow").assertIsOn().performClick()
        waitUntilAtLeastOneExists(hasText("Unsubscribe"), 5_000)
        assertEquals(setOf("Alpha", "Alpha clips"), follows(graph))
        onNodeWithText("Unsubscribe").performClick()
        waitUntilAtLeastOneExists(hasTestTag("detail-follow") and isOff(), 5_000)
        assertEquals(setOf("Alpha"), follows(graph))
        onAllNodesWithTag("link-tab-member").assertCountEquals(2)
    }

    @Test fun aMemberOpensItsOwnPage() = runComposeUiTest(420, 1000) {
        open()
        openMember(1)
        onNodeWithText("Go to channel").performClick()
        waitForIdle()
        assertEquals(ChannelRoute(clips.source, clips.creatorId, clips.name), stack.shown.lastOrNull())
    }

    @Test fun aboutKeepsEachMembersDescriptionUnderItsNameAndSource() = runComposeUiTest(420, 1000) {
        open()
        waitUntilAtLeastOneExists(hasTestTag("detail-tab-about"), 5_000)
        onNodeWithTag("detail-tab-about").performClick()
        waitForIdle()
        onAllNodesWithTag("detail-part").assertCountEquals(2)
        onNodeWithText("Films about lamps.").assertExists()
        onNodeWithText("Alpha clips · other").assertExists()
        onNodeWithText("Lamps, but shorter.").assertExists()
    }

    @Test fun aMemberTheAgeLimitHidesIsLeftOutAndTheOthersStay() = runComposeUiTest(420, 1000) {
        open(ContentGate(max = ContentRating.SUGGESTIVE, adultSources = setOf(clips.source)))
        waitUntilAtLeastOneExists(hasTestTag("link-tab-recent"), 5_000)
        onAllNodesWithTag("link-tab-member").assertCountEquals(1)
        onNodeWithText("Lamps").assertExists()
        assertNotTold("Alpha clips")
    }

    @Test fun anAdultMemberMasksThePageInSfwMode() = runComposeUiTest(420, 1000) {
        open(ContentGate(sfwMode = true, adultSources = setOf(clips.source)))
        openMember(1)
        listOf("Alpha", "Lamps", "other").forEach { assertNotTold(it) }
        onNodeWithTag("detail-follow").assertExists()
    }

    private fun ComposeUiTest.assertNotTold(text: String) = onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true), useUnmergedTree = true).assertCountEquals(0)
}
