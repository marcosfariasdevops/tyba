package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.autoload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentChapters
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentThreads
import io.gitlab.marcosfariasdev.tyba.sharedui.player.CommentsBelow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class CommentsBelowTest {
    private val item = PlayItem("s", "v", ContentType.VIDEO, "t", "u")

    @Composable
    private fun Page(content: @Composable (ScrollState) -> Unit) {
        val page = rememberScrollState()
        Column(Modifier.height(600.dp).verticalScroll(page)) { content(page) }
    }

    @Composable
    private fun threads(library: Library, fetch: suspend (String?) -> Page<Comment>): CommentThreads {
        val scope = rememberCoroutineScope()
        return remember { CommentThreads(scope, library.autoload(AutoloadList.COMMENTS), fetch = fetch) }
    }

    private val pages = mapOf<String?, Page<Comment>>(
        null to Page(listOf(Comment("a", "first comment", CreatorRef("UC1", "@alice"), likes = 1200, replies = 2, repliesCursor = "ra", pinned = true)), "p2"),
        "p2" to Page(listOf(Comment("b", "second page comment", CreatorRef("UC2", "@owner"), byCreator = true))),
        "ra" to Page(listOf(Comment("a.1", "a reply", CreatorRef("UC3", "@carol")))),
    )

    @Test fun pagesInAndExpandsReplies() = runComposeUiTest {
        setContent { TestHost(testLibrary()) { Page { CommentsBelow(threads(testLibrary()) { pages.getValue(it) }, item, {}, it) } } }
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
        setContent { TestHost(testLibrary()) { Page { CommentsBelow(threads(testLibrary()) { one.getValue(it) }, item, {}, it) } } }
        waitUntil { runCatching { onNodeWithText("1 reply").assertExists() }.isSuccess }
    }

    @Test fun likesShowInTheMetaRowAndTheCommentsHeadingIsGone() = runComposeUiTest {
        setContent { TestHost(testLibrary()) { Page { CommentsBelow(threads(testLibrary()) { pages.getValue(it) }, item, {}, it) } } }
        waitUntil { runCatching { onNodeWithText("first comment").assertExists() }.isSuccess }
        onNodeWithText("1.2K likes").assertExists()
        onNodeWithText("Comments").assertDoesNotExist()
    }

    @Test fun withAutoloadOffEveryPageWaitsForTheButton() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(autoloadPref(AutoloadList.COMMENTS), false) }
        setContent { TestHost(library) { Page { CommentsBelow(threads(library) { pages.getValue(it) }, item, {}, it) } } }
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
        setContent { TestHost(testLibrary()) { Page { CommentsBelow(threads(testLibrary()) { if (fail) error("offline") else pages.getValue(it) }, item, {}, it) } } }
        waitUntil { runCatching { onNodeWithText("Comments could not be loaded").assertExists() }.isSuccess }
        fail = false
        onNodeWithText("Retry").performClick()
        waitUntil { runCatching { onNodeWithText("first comment").assertExists() }.isSuccess }
    }

    @Test fun theThreeOrdersShowAndReportTheChoice() = runComposeUiTest {
        val picked = mutableListOf<CommentOrder>()
        setContent {
            TestHost(testLibrary()) {
                Page { CommentsBelow(threads(testLibrary()) { pages.getValue(it) }, item, {}, it, order = CommentOrder.LIKED, onOrder = { o -> picked += o }) }
            }
        }
        onNodeWithText("Most liked").assertExists()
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
            TestHost(testLibrary()) {
                var order by remember { mutableStateOf(CommentOrder.LIKED) }
                Page { CommentsBelow(threads(testLibrary()) { hearted.getValue(it) }, item, {}, it, order = order, onOrder = { o -> order = o }) }
            }
        }
        waitUntil { runCatching { onNodeWithText("plain one").assertExists() }.isSuccess }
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
                threads(testLibrary()) { feed.getValue(it) },
                item,
                onSeek,
                it,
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
        setContent { TestHost(testLibrary()) { Chapters(listOf(timeline)) } }
        rightClick("0:00 Intro")
        onNodeWithText("Use as chapters (3)").assertIsEnabled()
        onNodeWithText("Jump to 0:00").assertExists()
        onNodeWithText("Jump to 1:00").assertExists()
        onNodeWithText("Jump to 2:00").assertExists()
        onNodeWithText("Copy text").assertExists()
    }

    @Test fun aLongPressOpensTheSameMenu() = runComposeUiTest {
        setContent { TestHost(testLibrary()) { Chapters(listOf(timeline)) } }
        waitUntil { runCatching { onNodeWithText("0:00 Intro", substring = true).assertExists() }.isSuccess }
        onNodeWithText("0:00 Intro", substring = true).performTouchInput { longClick() }
        onNodeWithText("Use as chapters (3)").assertExists()
    }

    @Test fun withoutATimelineUseAsChaptersIsDisabled() = runComposeUiTest {
        setContent { TestHost(testLibrary()) { Chapters(listOf(plain)) } }
        rightClick("love")
        onNodeWithText("Use as chapters (no timeline found)").assertIsNotEnabled()
        onNodeWithText("Jump to 1:30").assertExists()
        onNodeWithText("Use 3 chapters").assertDoesNotExist()
    }

    @Test fun jumpToSeeksToTheTimestamp() = runComposeUiTest {
        val seeks = mutableListOf<Long>()
        setContent { TestHost(testLibrary()) { Chapters(listOf(plain)) { seeks += it } } }
        rightClick("love")
        onNodeWithText("Jump to 1:30").performClick()
        assertEquals(listOf(90_000L), seeks)
    }

    @Test fun usingFromTheMenuShowsTheBannerAndUndoRemovesIt() = runComposeUiTest {
        setContent { TestHost(testLibrary()) { Chapters(listOf(timeline)) } }
        rightClick("0:00 Intro")
        onNodeWithText("Use as chapters (3)").performClick()
        onNodeWithText("3 chapters from @alice").assertExists()
        onNodeWithText("Stop using chapters").assertExists()
        onNodeWithText("Undo").performClick()
        onNodeWithText("3 chapters from @alice").assertDoesNotExist()
        onNodeWithText("Use 3 chapters").assertExists()
    }

    @Test fun theButtonUnderAChapterListUsesAndStops() = runComposeUiTest {
        setContent { TestHost(testLibrary()) { Chapters(listOf(timeline, plain)) } }
        waitUntil { runCatching { onNodeWithText("Use 3 chapters").assertExists() }.isSuccess }
        onNodeWithText("Use 3 chapters").performClick()
        onNodeWithText("3 chapters from @alice").assertExists()
        onNodeWithText("Use 3 chapters").assertDoesNotExist()
        onNodeWithText("Stop using chapters").performClick()
        onNodeWithText("3 chapters from @alice").assertDoesNotExist()
        onNodeWithText("Use 3 chapters").assertExists()
    }
}
