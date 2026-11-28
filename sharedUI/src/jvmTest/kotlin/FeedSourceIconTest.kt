package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/** Feed items carry their source's icon on the thumbnail, as Browse results do (#81). */
@OptIn(ExperimentalTestApi::class)
class FeedSourceIconTest {
    @Test
    fun aFeedItemShowsItsSourceBadge() = runComposeUiTest {
        val db = testDatabase()
        val lib = testLibrary(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.setDensity(LayoutScreen.FEED, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
            db.feed().upsertAll(listOf(FeedItem("rss", "i1", "c1", "Alpha", ContentType.VIDEO, "Video 1", "u1", publishedAtMillis = now - 3 * 86_400_000L, fetchedAtMillis = now)))
        }
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasContentDescription("Video 1", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodes(hasContentDescription("Podcast / RSS"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
