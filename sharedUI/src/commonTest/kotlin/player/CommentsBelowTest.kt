package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.channels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class CommentsBelowTest : UiTest() {
    private val item = PlayItem("s", "v", ContentType.VIDEO, "t", "u")

    @Composable
    private fun Page(content: @Composable (ScrollState) -> Unit) {
        val page = rememberScrollState()
        Column(Modifier.height(600.dp).verticalScroll(page)) { content(page) }
    }

    // why: the links of a comment as the player's ViewModel hands them over, over a library of their own
    private fun links(graph: TestGraph = testGraph()) = CommentLinks(testLinkEvents(graph), testItemActions(graph).menuEvents(), {})

    @Composable
    private fun threads(graph: TestGraph, fetch: suspend (String?) -> Page<Comment>): CommentThreads {
        val scope = rememberCoroutineScope()
        return remember { CommentThreads(scope, graph.prefs.pref(autoloadPref(AutoloadList.COMMENTS)), fetch = fetch) }
    }

    private val pages = mapOf<String?, Page<Comment>>(
        null to Page(listOf(Comment("a", "first comment", CreatorRef("UC1", "@alice"), likes = 1200, replies = 2, repliesCursor = "ra", pinned = true)), "p2"),
        "p2" to Page(listOf(Comment("b", "second page comment", CreatorRef("UC2", "@owner"), byCreator = true))),
        "ra" to Page(listOf(Comment("a.1", "a reply", CreatorRef("UC3", "@carol")))),
    )

    @Test fun pagesInAndExpandsReplies() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Page { CommentsBelow(threads(testGraph()) { pages.getValue(it) }, item, {}, it, links()) } } }
        waitUntil { runCatching { onNodeWithText("second page comment").assertExists() }.isSuccess }
        onNodeWithText("@alice").assertExists()
        onNodeWithContentDescription("Pinned").assertExists()
        onNodeWithText("1.2K", substring = true, useUnmergedTree = true).assertExists()
        onNodeWithText("2 replies").performClick()
        waitUntil { runCatching { onNodeWithText("a reply").assertExists() }.isSuccess }
        onNodeWithText("Hide replies").performClick()
        waitForIdle()
        onNodeWithText("a reply").assertDoesNotExist()
    }

    @Test fun aSingleReplyIsSingular() = runComposeUiTest {
        val one = mapOf<String?, Page<Comment>>(null to Page(listOf(Comment("a", "only", CreatorRef("UC1", "@alice"), likes = 3, replies = 1, repliesCursor = "ra"))))
        setContent { TestHost(testGraph()) { Page { CommentsBelow(threads(testGraph()) { one.getValue(it) }, item, {}, it, links()) } } }
        waitUntil { runCatching { onNodeWithText("1 reply").assertExists() }.isSuccess }
    }

    @Test fun likesShowInTheMetaRowAndTheCommentsHeadingIsGone() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Page { CommentsBelow(threads(testGraph()) { pages.getValue(it) }, item, {}, it, links()) } } }
        waitUntil { runCatching { onNodeWithText("first comment").assertExists() }.isSuccess }
        onNodeWithText("1.2K likes").assertExists()
        onNodeWithText("Comments").assertDoesNotExist()
    }

    @Test fun withAutoloadOffEveryPageWaitsForTheButton() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(autoloadPref(AutoloadList.COMMENTS), false) }
        setContent { TestHost(graph) { Page { CommentsBelow(threads(graph) { pages.getValue(it) }, item, {}, it, links()) } } }
        waitForIdle()
        onNodeWithText("first comment").assertDoesNotExist()
        onNodeWithText("Load more comments").performClick()
        waitUntil { runCatching { onNodeWithText("first comment").assertExists() }.isSuccess }
        waitForIdle()
        onNodeWithText("second page comment").assertDoesNotExist()
        onNodeWithText("Load more comments").performClick()
        waitUntil { runCatching { onNodeWithText("second page comment").assertExists() }.isSuccess }
        onNodeWithText("Load more comments").assertDoesNotExist()
    }

    @Test fun aFailedPageOffersRetry() = runComposeUiTest {
        var fail = true
        setContent { TestHost(testGraph()) { Page { CommentsBelow(threads(testGraph()) { if (fail) error("offline") else pages.getValue(it) }, item, {}, it, links()) } } }
        waitUntil { runCatching { onNodeWithText("Comments could not be loaded").assertExists() }.isSuccess }
        fail = false
        onNodeWithText("Retry").performClick()
        waitUntil { runCatching { onNodeWithText("first comment").assertExists() }.isSuccess }
    }

    @Test fun theHeadingsMenuHasTheThreeOrdersAndReportsTheChoice() = runComposeUiTest {
        val picked = mutableListOf<CommentOrder>()
        setContent {
            TestHost(testGraph()) { CommentsHeading(CommentOrder.LIKED, { o -> picked += o }) }
        }
        onNodeWithTag("comments-order").assertTextEquals("Most liked").performClick()
        onNode(hasText("Most liked") and isSelected()).assertExists()
        onNodeWithText("Most recent").assertExists()
        onNodeWithText("Hearted by creator").performClick()
        assertEquals(listOf(CommentOrder.HEARTED), picked)
    }

    @Test fun heartedByCreatorShowsOnlyHeartedComments() = runComposeUiTest {
        val hearted = mapOf<String?, Page<Comment>>(
            null to Page(
                listOf(
                    Comment("a", "plain one", CreatorRef("UC1", "@alice")),
                    Comment("b", "loved one", CreatorRef("UC2", "@bob"), hearted = true),
                ),
            ),
        )
        setContent {
            TestHost(testGraph()) {
                var order by remember { mutableStateOf(CommentOrder.LIKED) }
                Page {
                    CommentsHeading(order, { o -> order = o })
                    CommentsBelow(threads(testGraph()) { hearted.getValue(it) }, item, {}, it, links(), order = order)
                }
            }
        }
        waitUntil { runCatching { onNodeWithText("plain one").assertExists() }.isSuccess }
        onNodeWithTag("comments-order").performClick()
        onNodeWithText("Hearted by creator").performClick()
        waitForIdle()
        onNodeWithText("loved one").assertExists()
        onNodeWithText("plain one").assertDoesNotExist()
    }

    private val timeline = Comment("tl", "Timeline\n0:00 Intro\n1:00 Middle\n2:00 End", CreatorRef("UC1", "@alice"), likes = 9)
    private val plain = Comment("pl", "love 1:30 so much", CreatorRef("UC2", "@bob"))

    @Composable
    private fun Chapters(comments: List<Comment>, onSeek: (Long) -> Unit = {}) {
        var using by remember { mutableStateOf<CommentChapters?>(null) }
        val feed = mapOf<String?, Page<Comment>>(null to Page(comments))
        Page {
            CommentsBelow(
                threads(testGraph()) { feed.getValue(it) },
                item,
                onSeek,
                it,
                links(),
                chapters = using,
                onUseChapters = { c, list -> using = CommentChapters(c.id, c.author?.name.orEmpty(), list) },
                onStopChapters = { using = null },
            )
        }
    }

    private fun ComposeUiTest.rightClick(text: String) {
        waitUntil { runCatching { onNodeWithText(text, substring = true).assertExists() }.isSuccess }
        onNodeWithText(text, substring = true).performMouseInput { rightClick() }
    }

    @Test fun rightClickOpensTheMenuWithChaptersJumpsAndCopy() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Chapters(listOf(timeline)) } }
        rightClick("0:00 Intro")
        onNodeWithText("Use as chapters (3)").assertIsEnabled()
        onNodeWithText("Jump to 0:00").assertExists()
        onNodeWithText("Jump to 1:00").assertExists()
        onNodeWithText("Jump to 2:00").assertExists()
        onNodeWithText("Copy text").assertExists()
    }

    @Test fun aLongPressBesideTheTextOpensTheSameMenu() = runComposeUiTest {
        // why: the avatar of an author with no channel takes no press of its own; a long press on the text itself is CommentTextLongPressTest's
        setContent { TestHost(testGraph()) { Chapters(listOf(Comment("np", "so good", CreatorRef("", "@anon")))) } }
        waitUntil { runCatching { onNodeWithTag("comment-avatar-np").assertExists() }.isSuccess }
        onNodeWithTag("comment-avatar-np").performTouchInput { longClick() }
        onNodeWithText("Copy text").assertExists()
    }

    @Test fun withoutATimelineUseAsChaptersIsDisabled() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Chapters(listOf(plain)) } }
        rightClick("love")
        onNodeWithText("Use as chapters (no timeline found)").assertIsNotEnabled()
        onNodeWithText("Jump to 1:30").assertExists()
        onNodeWithText("Use 3 chapters").assertDoesNotExist()
    }

    @Test fun jumpToSeeksToTheTimestamp() = runComposeUiTest {
        val seeks = mutableListOf<Long>()
        setContent { TestHost(testGraph()) { Chapters(listOf(plain)) { seeks += it } } }
        rightClick("love")
        onNodeWithText("Jump to 1:30").performClick()
        assertEquals(listOf(90_000L), seeks)
    }

    @Test fun usingFromTheMenuShowsTheBannerAndUndoRemovesIt() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Chapters(listOf(timeline)) } }
        rightClick("0:00 Intro")
        onNodeWithText("Use as chapters (3)").performClick()
        onNodeWithText("3 chapters from @alice").assertExists()
        onNodeWithText("Stop using chapters").assertExists()
        onNodeWithText("Undo").performClick()
        onNodeWithText("3 chapters from @alice").assertDoesNotExist()
        onNodeWithText("Use 3 chapters").assertExists()
    }

    @Test fun theButtonUnderAChapterListUsesAndStops() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Chapters(listOf(timeline, plain)) } }
        waitUntil { runCatching { onNodeWithText("Use 3 chapters").assertExists() }.isSuccess }
        onNodeWithText("Use 3 chapters").performClick()
        onNodeWithText("3 chapters from @alice").assertExists()
        onNodeWithText("Use 3 chapters").assertDoesNotExist()
        onNodeWithText("Stop using chapters").performClick()
        onNodeWithText("3 chapters from @alice").assertDoesNotExist()
        onNodeWithText("Use 3 chapters").assertExists()
    }

    @Test fun tappingCommentOrReplyAuthorNameOrAvatarOpensItsChannel() = runComposeUiTest {
        val stack = NavState()
        val feed = mapOf<String?, Page<Comment>>(
            null to Page(
                listOf(
                    Comment(
                        "a",
                        "top comment",
                        CreatorRef("UC1", "@alice", "https://example.com/a.png"),
                        replies = 1,
                        repliesCursor = "ra",
                    ),
                ),
            ),
            "ra" to Page(
                listOf(
                    Comment("a.1", "reply comment", CreatorRef("UC3", "@carol", "https://example.com/c.png")),
                ),
            ),
        )
        val graph = testGraph()
        setContent {
            TestHost(graph, shell = testShell(stack = stack)) {
                Page { CommentsBelow(threads(graph) { feed.getValue(it) }, item, {}, it, links()) }
            }
        }
        waitUntil { runCatching { onNodeWithText("top comment").assertExists() }.isSuccess }
        val alice = ChannelRoute("s", "UC1", "@alice", "https://example.com/a.png")
        assertEquals(Role.Button, onNodeWithText("@alice").assertHasClickAction().fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertEquals(Role.Button, onNodeWithTag("comment-avatar-a").assertHasClickAction().fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        onNodeWithText("@alice").performClick()
        onNodeWithTag("comment-avatar-a").performClick()
        assertEquals(listOf(alice, alice), stack.channels)

        onNodeWithText("1 reply").performClick()
        waitUntil { runCatching { onNodeWithText("reply comment").assertExists() }.isSuccess }
        val carol = ChannelRoute("s", "UC3", "@carol", "https://example.com/c.png")
        assertEquals(Role.Button, onNodeWithText("@carol").assertHasClickAction().fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertEquals(Role.Button, onNodeWithTag("comment-avatar-a.1").assertHasClickAction().fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        onNodeWithText("@carol").performClick()
        onNodeWithTag("comment-avatar-a.1").performClick()
        assertEquals(listOf(alice, alice, carol, carol), stack.channels)
    }

    @Test fun blankOrMissingAuthorIdStaysNonInteractive() = runComposeUiTest {
        val stack = NavState()
        val feed = mapOf<String?, Page<Comment>>(
            null to Page(
                listOf(
                    Comment("blank", "from blank id", CreatorRef("   ", "@anon"), replies = 1, repliesCursor = "rb"),
                    Comment("missing", "from null author", author = null),
                ),
            ),
            "rb" to Page(
                listOf(Comment("blank.1", "reply blank id", CreatorRef("", "@guest"))),
            ),
        )
        val graph = testGraph()
        setContent {
            TestHost(graph, shell = testShell(stack = stack)) {
                Page { CommentsBelow(threads(graph) { feed.getValue(it) }, item, {}, it, links()) }
            }
        }
        waitUntil { runCatching { onNodeWithText("from blank id").assertExists() }.isSuccess }
        onNodeWithText("1 reply").performClick()
        waitUntil { runCatching { onNodeWithText("reply blank id").assertExists() }.isSuccess }

        for (name in listOf("@anon", "@guest")) {
            val node = onNodeWithText(name).assertHasNoClickAction()
            assertNull(node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
            node.performClick()
        }
        for (tag in listOf("comment-avatar-blank", "comment-avatar-missing", "comment-avatar-blank.1")) {
            val node = onNodeWithTag(tag).assertHasNoClickAction()
            assertNull(node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
            node.performClick()
        }
        assertEquals(emptyList(), stack.channels)
    }
}
