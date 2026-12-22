package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CreatorAvatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** #578: the compact Feed's channel strip orders by newest, filters inline, scopes to groups, and single-column cards use 40dp avatars. */
@OptIn(ExperimentalTestApi::class)
class FeedChannelStripTest : UiTest() {
    private fun item(id: String, creator: String, name: String, at: Long) = FeedItem("s", id, creator, name, ContentType.VIDEO, id, "u", publishedAtMillis = at, fetchedAtMillis = at)

    @Test fun ordersByEachChannelsNewestItem() {
        val channels = stripChannels(listOf(item("1", "c1", "A", 10), item("2", "c2", "B", 20), item("3", "c1", "A", 5)), emptyMap())
        assertEquals(listOf("c2", "c1"), channels.map { it.creatorId })
    }

    @Test fun aTapSelectsTheChannelAndASecondTapClearsIt() = runComposeUiTest(1000, 800) {
        var selected by mutableStateOf<String?>(null)
        val channel = StripChannel("s", "c1", "Alice", null, 1)
        setContent { TestHost(testGraph(), shell = testShell(expanded = true)) { FeedChannelStrip(listOf(channel), selected, onSelect = { selected = it }, onOpen = {}, onAll = {}) } }
        onNodeWithText("Alice").performClick()
        waitForIdle()
        assertEquals("s/c1", selected)
        onNodeWithText("Alice").performClick()
        waitForIdle()
        assertEquals(null, selected)
    }

    @Test fun tappingAllCallsOnAll() = runComposeUiTest(1000, 800) {
        var allCalled = false
        val channel = StripChannel("s", "c1", "Alice", null, 1)
        setContent { TestHost(testGraph(), shell = testShell(expanded = true)) { FeedChannelStrip(listOf(channel), null, onSelect = {}, onOpen = {}, onAll = { allCalled = true }) } }
        onNodeWithText("All").performClick()
        waitForIdle()
        assertTrue(allCalled)
    }

    @Test fun aLongPressOpensTheChannel() = runComposeUiTest(1000, 800) {
        var opened: StripChannel? = null
        val channel = StripChannel("s", "c1", "Alice", null, 1)
        setContent { TestHost(testGraph(), shell = testShell(expanded = true)) { FeedChannelStrip(listOf(channel), null, onSelect = {}, onOpen = { opened = it }, onAll = {}) } }
        onNodeWithText("Alice").performTouchInput { longClick() }
        assertEquals("c1", opened?.creatorId)
    }

    @Test fun compactFeedStripFiltersInlineAndScopesToActiveGroup() = runComposeUiTest(411, 891) {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        val subAlpha = Subscription("rss", "c1", "Alpha")
        val subBeta = Subscription("rss", "c2", "Beta")
        val onlyAlpha = runBlocking {
            db.subscriptions().insertIgnore(listOf(subAlpha, subBeta))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "v1", "c1", "Alpha", ContentType.VIDEO, "Alpha Video", "https://e/1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("rss", "v2", "c2", "Beta", ContentType.VIDEO, "Beta Video", "https://e/2", publishedAtMillis = now - 1_000, fetchedAtMillis = now),
                ),
            )
            lib.groups.create("OnlyAlpha", members = listOf(subAlpha.key))
        }
        setContent {
            TestHost(lib, shell = testShell()) {
                CompositionLocalProvider(LocalCompactWindow provides true) {
                    FeedScreen({}, onOpenSubscriptions = {})
                }
            }
        }
        waitUntil { onAllNodesWithTag("feed-channel-strip").fetchSemanticsNodes().isNotEmpty() }
        waitUntil { onAllNodesWithText("Alpha").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Beta").assertExists()
        onNode(hasContentDescription("Alpha Video", substring = true)).assertExists()
        onNode(hasContentDescription("Beta Video", substring = true)).assertExists()

        // why: a picked channel also shows as an applied chip with the same name
        val stripChannel = onNode(hasText("Alpha") and hasAnyAncestor(hasTestTag("feed-channel-strip")))
        stripChannel.performClick()
        waitUntil { onAllNodes(hasContentDescription("Beta Video", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Alpha Video", substring = true)).assertExists()
        // why: the strip keeps the channels the pick left out of the list, so another one is a tap away
        onNode(hasText("Beta") and hasAnyAncestor(hasTestTag("feed-channel-strip"))).assertExists()

        stripChannel.performClick()
        waitUntil { onAllNodes(hasContentDescription("Beta Video", substring = true)).fetchSemanticsNodes().isNotEmpty() }

        waitUntil { onAllNodesWithTag("feed-filter-action").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-action").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-group-$onlyAlpha-include").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("feed-filter-group-$onlyAlpha-include").performScrollTo().performClick()
        onNodeWithTag("feed-filter-apply").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
        waitUntil { onAllNodesWithText("Beta").fetchSemanticsNodes().isEmpty() }
        onNodeWithText("Alpha").assertExists()
    }

    @Test fun cardAvatarIs40DpOnSingleColumnAnd28DpOnMultiColumn() = runComposeUiTest(1000, 800) {
        val lib = testGraph()
        val item = PlayItem("s", "v", ContentType.VIDEO, "T", "https://e/v", creatorId = "c", creatorName = "Alice")
        var singleColumn by mutableStateOf(true)
        setContent {
            TestHost(lib, shell = testShell(expanded = true)) {
                MediaCard(MediaItemUi(item), NoMenu, {}, creatorAvatar = CreatorAvatar(null), largeAvatar = singleColumn)
            }
        }
        onNodeWithTag("card-avatar", useUnmergedTree = true).assertWidthIsEqualTo(Sizes.avatar)
        singleColumn = false
        waitForIdle()
        onNodeWithTag("card-avatar", useUnmergedTree = true).assertWidthIsEqualTo(28.dp)
    }
}
