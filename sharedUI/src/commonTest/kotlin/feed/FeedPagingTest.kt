package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FEED_PAGE
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class FeedPagingTest : UiTest() {
    @Test fun scrollingNearTheEndLoadsTheNextPage() = runComposeUiTest {
        val n = FEED_PAGE * 2 + 20
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
            db.feed().upsertAll(
                (0 until n).map {
                    FeedItem("rss", "i$it", "c1", "Alpha", ContentType.VIDEO, "Video $it", "u$it", publishedAtMillis = now - it * 1_000L, fetchedAtMillis = now)
                },
            )
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        // why: a card merges its text into one content description
        fun card(i: Int) = hasContentDescription("Video $i", substring = true)
        onNode(card(FEED_PAGE)).assertDoesNotExist()
        for (last in listOf(FEED_PAGE - 1, 2 * FEED_PAGE - 1, n - 1)) {
            // why: the next page loads off the main thread, so the index only exists once it has landed
            waitUntil(timeoutMillis = 10_000) { runCatching { onNode(hasScrollToIndexAction()).performScrollToIndex(last) }.isSuccess }
            waitForIdle()
        }
        onNode(card(n - 1)).assertExists()
    }
}
