package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performSemanticsAction
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupDraft
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.GroupEditor
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.TestGroupEditor
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// why: v2, whose StandardTestDispatcher runs effects on the test thread; the v1 runner's UnconfinedTestDispatcher resumes a
// collectAsState of a flowOn(Default) flow on a worker thread, whose state write races the frame and can be missed for good (#269)

/** ADR 0006 in the UI: the Add to media link picker, the media link page and Edit members, the Subscriptions rows and the group editor's rows. */
@OptIn(ExperimentalTestApi::class)
class MediaLinkUiTest {
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val clips = Subscription("other", "clips", "Alpha clips")
    private val gamma = Subscription("third", "g", "Gamma")
    private val db = testDatabase()
    private val graph: TestGraph = testGraph(db)

    private fun subs(vararg s: Subscription) = runBlocking { db.subscriptions().insertIgnore(s.toList()) }
    private fun link(a: Subscription, b: Subscription): Long = runBlocking { graph.mediaLinkRepository.newMediaLink(a.asMember(), b.asMember()) }
    private fun links(): MediaLinks = runBlocking { graph.mediaLinkRepository.mediaLinks().first() }

    private fun ComposeUiTest.assertTagCount(tag: String, count: Int) {
        waitForIdle()
        assertEquals(count, onAllNodesWithTag(tag).fetchSemanticsNodes().size)
    }

    private fun ComposeUiTest.assertExists(matcher: SemanticsMatcher) {
        waitForIdle()
        onAllNodes(matcher).onFirst().assertExists()
    }

    private fun ComposeUiTest.assertIdle(condition: () -> Boolean) {
        waitForIdle()
        assertTrue(condition())
    }

    @Test fun pickingAnExistingMediaLinkAddsTheMemberToIt() = runComposeUiTest(1000, 800) {
        subs(alpha, clips, gamma)
        val id = link(alpha, clips)
        setContent { TestHost(graph) { AddToMediaLinkScreen(gamma.asMember(), wide = true) {} } }
        assertTagCount("link-picker-link", 1)
        onNodeWithTag("link-picker-link").performClick()
        assertIdle { gamma.memberKey in links().byId(id)?.keys.orEmpty() }
        assertEquals(1, links().links.size)
    }

    @Test fun newMediaLinkPicksASubscriptionAndOpensTheNewPage() = runComposeUiTest(1000, 800) {
        subs(alpha, clips, gamma)
        val stack = NavState()
        setContent { TestHost(graph, shell = testShell(stack = stack)) { AddToMediaLinkScreen(alpha.asMember(), wide = true) {} } }
        assertExists(hasTestTag("link-picker-new"))
        onNodeWithTag("link-picker-new").performClick()
        // why: the search field starts with the member's title, so only the subscriptions named like it are listed
        assertTagCount("link-picker-sub", 1)
        onNode(hasTestTag("link-picker-sub") and hasText("Alpha clips", substring = true), useUnmergedTree = false).performClick()
        assertIdle { links().links.size == 1 }
        val made = links().links.single()
        assertEquals(listOf(alpha.memberKey, clips.memberKey), made.keys)
        assertIdle { stack.shown.lastOrNull() is MediaLinkRoute }
        assertEquals(made.id, (stack.shown.last() as MediaLinkRoute).id)
    }

    @Test fun thePageShowsRecentThenOneTabPerMember() = runComposeUiTest(1000, 900) {
        subs(alpha, clips, gamma)
        val id = link(alpha, clips)
        runBlocking { graph.mediaLinkRepository.addToMediaLink(id, gamma.asMember()) }
        setContent { TestHost(graph, shell = testShell(rail = true)) { MediaLinkScreen(MediaLinkRoute(id), {}, onBack = {}, viewModel = remember { testMediaLinkViewModel(graph, MediaLinkRoute(id)) }) } }
        assertExists(hasTestTag("link-tab-recent"))
        assertTagCount("link-tab-member", 3)
        assertTagCount("link-member", 0)
        onAllNodesWithTag("link-tab-member").onFirst().performClick()
        assertTagCount("link-member", 1)
    }

    @Test fun editMembersMovesAMemberDownAndRemovingTheLastButOneClosesThePage() = runComposeUiTest(1000, 900) {
        subs(alpha, clips)
        val id = link(alpha, clips)
        var closed = false
        setContent { TestHost(graph, shell = testShell(rail = true)) { MediaLinkScreen(MediaLinkRoute(id), {}, onBack = { closed = true }, viewModel = remember { testMediaLinkViewModel(graph, MediaLinkRoute(id)) }) } }
        assertExists(hasText("Edit members") and hasClickAction())
        onNode(hasText("Edit members") and hasClickAction()).performClick()
        assertTagCount("link-edit-member", 2)
        onAllNodesWithTag("link-edit-member").onFirst().performCustomAccessibilityActionWithLabel("Move Alpha down")
        assertIdle { links().byId(id)?.keys == listOf(clips.memberKey, alpha.memberKey) }
        onAllNodes(hasContentDescription("Remove from media link") and hasClickAction()).onFirst().performClick()
        assertExists(hasText("Remove from media link") and hasClickAction())
        onNode(hasText("Remove from media link") and hasClickAction()).performClick()
        assertIdle { links().byId(id) == null && closed }
    }

    @Test fun aSubscriptionInTwoMediaLinksShowsInsideEachAndNotOnItsOwn() = runComposeUiTest(1000, 800) {
        subs(alpha, clips, gamma)
        link(alpha, clips)
        link(alpha, gamma)
        setContent { TestHost(graph) { SubscriptionsScreen(onManageGroups = {}, onBack = {}, viewModel = testSubscriptionsViewModel(graph)) } }
        assertIdle { onAllNodesWithTag("link-member-icons", useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
        assertTrue(onAllNodesWithTag("channel-cell").fetchSemanticsNodes().isEmpty() && onAllNodesWithTag("channel-row").fetchSemanticsNodes().isEmpty())
    }

    // why: tall, so the editor's lazy list composes the media link rows under its form without scrolling
    @Test fun tickingAMediaLinkInTheGroupEditorTicksNoneOfItsMembers() = runComposeUiTest(1000, 2400) {
        subs(alpha, clips)
        val id = link(alpha, clips)
        val draft = GroupDraft(null)
        setContent { TestHost(graph) { TestGroupEditor(graph, draft, onDone = {}) } }
        assertExists(hasTestTag("media-link-row"))
        // why: the row can sit below the fold of the editor's list; the click action needs no pointer over it
        onNodeWithTag("media-link-row").performSemanticsAction(SemanticsActions.OnClick)
        assertIdle { id in draft.mediaLinks }
        assertTrue(draft.added.isEmpty() && draft.banned.isEmpty())
    }

    @Test fun addMemberFromEditMembersAddsAPickedSubscriptionWithItsSeriesType() = runComposeUiTest(1000, 900) {
        val manga = Subscription("hub", "manga-1", "Alpha manga", kind = SubscriptionKind.SERIES)
        subs(alpha, clips, manga)
        runBlocking {
            db.feed().upsertAll(listOf(FeedItem("hub", "m1", "manga-1", "Alpha manga", ContentType.COMIC, "Chapter 1", "https://h/m1")))
        }
        val id = link(alpha, clips)
        setContent { TestHost(graph, shell = testShell(rail = true)) { MediaLinkScreen(MediaLinkRoute(id), {}, onBack = {}, viewModel = remember { testMediaLinkViewModel(graph, MediaLinkRoute(id)) }) } }
        assertExists(hasText("Edit members") and hasClickAction())
        onNode(hasText("Edit members") and hasClickAction()).performClick()
        assertExists(hasTestTag("link-add-member"))
        onNodeWithTag("link-add-member").performClick()
        // why: the search starts with the link's name, and the members already in it are not offered
        assertTagCount("link-picker-sub", 1)
        onNodeWithTag("link-picker-sub").performClick()
        assertIdle { manga.memberKey in links().byId(id)?.keys.orEmpty() }
        assertEquals(ContentType.COMIC, links().byId(id)!!.members.first { it.key == manga.memberKey }.member.type)
    }
}
