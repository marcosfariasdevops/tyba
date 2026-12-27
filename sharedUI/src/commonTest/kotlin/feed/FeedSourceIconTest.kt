package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.waitUntilAtLeastOneExists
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

/** Feed items carry their source's icon on the thumbnail (#81) while the follows come from more than one source, or it would say the same on every card. */
@OptIn(ExperimentalTestApi::class)
class FeedSourceIconTest : UiTest() {
    private fun ComposeUiTest.feedOf(vararg follows: Subscription) {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            follows.forEach { db.subscriptions().upsert(it) }
            db.feed().upsertAll(listOf(FeedItem("rss", "i1", "c1", "Alpha", ContentType.VIDEO, "Video 1", "u1", publishedAtMillis = now - 3 * 86_400_000L, fetchedAtMillis = now)))
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Video 1", substring = true))
    }

    private val badge = hasContentDescription("Podcast / RSS")

    @Test
    fun followsOfOneSourceShowNoSourceBadge() = runComposeUiTest {
        feedOf(Subscription("rss", "c1", "Alpha"), Subscription("rss", "c2", "Beta"))
        onNode(badge, useUnmergedTree = true).assertDoesNotExist()
    }

    /** The other source has no entry in the list, so the follows decide and not the pages read so far. */
    @Test
    fun followsOfTwoSourcesShowTheBadgeWhateverThePageHolds() = runComposeUiTest {
        feedOf(Subscription("rss", "c1", "Alpha"), Subscription("other", "c2", "Beta"))
        assertTrue(onAllNodes(badge, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
