package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FEED_PAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class FeedPagingTest {
    @Test fun scrollingNearTheEndLoadsTheNextPage() = runComposeUiTest {
        val n = FEED_PAGE * 2 + 20
        val db = testDatabase()
        val lib = testLibrary(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.setDensity(LayoutScreen.FEED, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
            db.feed().upsertAll(
                (0 until n).map {
                    FeedItem("rss", "i$it", "c1", "Alpha", ContentType.VIDEO, "Video $it", "u$it", publishedAtMillis = now - it * 1_000L, fetchedAtMillis = now)
                },
            )
        }
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        // why: the seeded rows arrive from Room's IO dispatcher, which waitForIdle does not track
        waitUntilAtLeastOneExists(hasContentDescription("Video 0", substring = true), 15_000)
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
