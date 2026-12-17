package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/** Feed items carry their source's icon on the thumbnail, as Browse results do (#81). */
@OptIn(ExperimentalTestApi::class)
class FeedSourceIconTest : UiTest() {
    @Test
    fun aFeedItemShowsItsSourceBadge() = runComposeUiTest {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
            db.feed().upsertAll(listOf(FeedItem("rss", "i1", "c1", "Alpha", ContentType.VIDEO, "Video 1", "u1", publishedAtMillis = now - 3 * 86_400_000L, fetchedAtMillis = now)))
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        assertTrue(onAllNodes(hasContentDescription("Podcast / RSS"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
