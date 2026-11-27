package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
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
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.addToMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.mediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.newMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val WAIT = 30_000L

// why: v2, whose StandardTestDispatcher runs effects on the test thread; the v1 runner's UnconfinedTestDispatcher resumes a
// collectAsState of a flowOn(Default) flow on a worker thread, whose state write races the frame and can be missed for good (#269)

/** ADR 0071 in the UI: the Add to media link picker, the media link page and Edit members, the Subscriptions rows and the group editor's rows. */
@OptIn(ExperimentalTestApi::class)
class MediaLinkUiTest {
    private val alpha = Subscription("rss", "https://h/alpha", "Alpha")
    private val clips = Subscription("other", "clips", "Alpha clips")
    private val gamma = Subscription("third", "g", "Gamma")
    private val db = testDatabase()
    private val library: Library = testLibrary(db)

    private fun subs(vararg s: Subscription) = runBlocking { db.subscriptions().insertIgnore(s.toList()) }
    private fun link(a: Subscription, b: Subscription): Long = runBlocking { library.newMediaLink(a.asMember(), b.asMember()) }
    private fun links(): MediaLinks = runBlocking { library.mediaLinks().first() }

    // why: Room's flows answer on their own thread, so waitForIdle can return before the rows are there
    private fun ComposeUiTest.awaitTag(tag: String, count: Int) = waitUntil(timeoutMillis = WAIT) { onAllNodesWithTag(tag).fetchSemanticsNodes().size == count }

    @Test fun pickingAnExistingMediaLinkAddsTheMemberToIt() = runDesktopComposeUiTest(1000, 800) {
        subs(alpha, clips, gamma)
        val id = link(alpha, clips)
        setContent { TestHost(library) { AddToMediaLinkPicker(library, gamma.asMember(), wide = true) {} } }
        awaitTag("link-picker-link", 1)
        onNodeWithTag("link-picker-link").performClick()
        waitUntil(timeoutMillis = WAIT) { gamma.memberKey in links().byId(id)?.keys.orEmpty() }
        assertEquals(1, links().links.size)
    }

    @Test fun newMediaLinkPicksASubscriptionAndOpensTheNewPage() = runDesktopComposeUiTest(1000, 800) {
        subs(alpha, clips, gamma)
        val stack = ListStack()
        setContent { TestHost(library, shell = testShell(stack = stack)) { AddToMediaLinkPicker(library, alpha.asMember(), wide = true) {} } }
        waitUntilAtLeastOneExists(hasTestTag("link-picker-new"), WAIT)
        onNodeWithTag("link-picker-new").performClick()
        // why: the search field starts with the member's title, so only the subscriptions named like it are listed
        awaitTag("link-picker-sub", 1)
        onNode(hasTestTag("link-picker-sub") and hasText("Alpha clips", substring = true), useUnmergedTree = false).performClick()
        waitUntil(timeoutMillis = WAIT) { links().links.size == 1 }
        val made = links().links.single()
        assertEquals(listOf(alpha.memberKey, clips.memberKey), made.keys)
        waitUntil(timeoutMillis = WAIT) { stack.routes.lastOrNull() is MediaLinkRoute }
        assertEquals(made.id, (stack.routes.last() as MediaLinkRoute).id)
    }

    @Test fun thePageShowsRecentThenOneTabPerMember() = runDesktopComposeUiTest(1000, 900) {
        subs(alpha, clips, gamma)
        val id = link(alpha, clips)
        runBlocking { library.addToMediaLink(id, gamma.asMember()) }
        setContent { TestHost(library, shell = testShell(rail = true)) { MediaLinkScreen(library, MediaLinkRoute(id), onBack = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("link-tab-recent"), WAIT)
        awaitTag("link-tab-member", 3)
        awaitTag("link-member", 3)
    }

    @Test fun editMembersMovesAMemberDownAndRemovingTheLastButOneClosesThePage() = runDesktopComposeUiTest(1000, 900) {
        subs(alpha, clips)
        val id = link(alpha, clips)
        var closed = false
        setContent { TestHost(library, shell = testShell(rail = true)) { MediaLinkScreen(library, MediaLinkRoute(id), onBack = { closed = true }) } }
        waitUntilAtLeastOneExists(hasTestTag("link-edit-members"), WAIT)
        onNodeWithTag("link-edit-members").performClick()
        awaitTag("link-edit-member", 2)
        onAllNodesWithTag("link-edit-member").onFirst().performCustomAccessibilityActionWithLabel("Move Alpha down")
        waitUntil(timeoutMillis = WAIT) { links().byId(id)?.keys == listOf(clips.memberKey, alpha.memberKey) }
        onAllNodes(hasContentDescription("Remove from media link") and hasClickAction()).onFirst().performClick()
        waitUntilAtLeastOneExists(hasText("Remove from media link") and hasClickAction(), WAIT)
        onNode(hasText("Remove from media link") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = WAIT) { links().byId(id) == null && closed }
    }

    @Test fun aSubscriptionInTwoMediaLinksShowsInsideEachAndNotOnItsOwn() = runDesktopComposeUiTest(1000, 800) {
        subs(alpha, clips, gamma)
        link(alpha, clips)
        link(alpha, gamma)
        setContent { TestHost(library) { SubscriptionsScreen(library, onManageGroups = {}, onBack = {}) } }
        waitUntil(timeoutMillis = WAIT) { onAllNodesWithTag("link-member-icons", useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
        assertTrue(onAllNodesWithTag("channel-cell").fetchSemanticsNodes().isEmpty() && onAllNodesWithTag("channel-row").fetchSemanticsNodes().isEmpty())
    }

    // why: tall, so the editor's lazy list composes the media link rows under its form without scrolling
    @Test fun tickingAMediaLinkInTheGroupEditorTicksNoneOfItsMembers() = runDesktopComposeUiTest(1000, 2400) {
        subs(alpha, clips)
        val id = link(alpha, clips)
        val draft = GroupDraft(null)
        setContent { TestHost(library) { GroupEditor(library, draft, onDone = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("media-link-row"), WAIT)
        // why: the row can sit below the fold of the editor's list; the click action needs no pointer over it
        onNodeWithTag("media-link-row").performSemanticsAction(SemanticsActions.OnClick)
        waitUntil(timeoutMillis = WAIT) { id in draft.mediaLinks }
        assertTrue(draft.added.isEmpty() && draft.banned.isEmpty())
    }

    @Test fun addMemberFromEditMembersAddsAPickedSubscriptionWithItsSeriesType() = runDesktopComposeUiTest(1000, 900) {
        val manga = Subscription("hub", "manga-1", "Alpha manga", kind = SubscriptionKind.SERIES)
        subs(alpha, clips, manga)
        runBlocking {
            db.feed().upsertAll(listOf(FeedItem("hub", "m1", "manga-1", "Alpha manga", ContentType.COMIC, "Chapter 1", "https://h/m1")))
        }
        val id = link(alpha, clips)
        setContent { TestHost(library, shell = testShell(rail = true)) { MediaLinkScreen(library, MediaLinkRoute(id), onBack = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("link-edit-members"), WAIT)
        onNodeWithTag("link-edit-members").performClick()
        waitUntilAtLeastOneExists(hasTestTag("link-add-member"), WAIT)
        onNodeWithTag("link-add-member").performClick()
        // why: the search starts with the link's name, and the members already in it are not offered
        awaitTag("link-picker-sub", 1)
        onNodeWithTag("link-picker-sub").performClick()
        waitUntil(timeoutMillis = WAIT) { manga.memberKey in links().byId(id)?.keys.orEmpty() }
        assertEquals(ContentType.COMIC, links().byId(id)!!.members.first { it.key == manga.memberKey }.member.type)
    }
}
