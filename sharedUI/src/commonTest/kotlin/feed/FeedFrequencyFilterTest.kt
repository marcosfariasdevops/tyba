package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class FeedFrequencyFilterTest : UiTest() {
    @Test fun rarelyChipKeepsOnlyRareChannels() = runComposeUiTest(1600, 900) {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        val day = 24 * 60 * 60 * 1000L
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "daily", "Daily"))
            db.subscriptions().upsert(Subscription("rss", "rare", "Rare"))
            // why: a refresh round stores every gap from the feed, so the daily channel needs real uploads
            db.feed().upsertAll(
                (0 until 4).map {
                    FeedItem("rss", "d$it", "daily", "Daily", ContentType.VIDEO, "Daily upload $it", "d$it", publishedAtMillis = now - it * day, fetchedAtMillis = now)
                } + FeedItem("rss", "r1", "rare", "Rare", ContentType.VIDEO, "Rare upload", "r1", publishedAtMillis = now - day / 2, fetchedAtMillis = now),
            )
            lib.feed.refresh()
        }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-frequency-RARELY-include"))
        onNodeWithTag("feed-filter-frequency-RARELY-include").performScrollTo().performClick()
        onNodeWithTag("feed-filter-apply").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }

        waitUntil { onAllNodes(hasContentDescription("Daily upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Rare upload", substring = true)).assertExists()
    }

    @Test fun theMusicFeedOffersOnlyMonthlyAndRarely() = runComposeUiTest(1600, 900) {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        val day = 24 * 60 * 60 * 1000L
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            lib.prefs.set(FeedKindPref, FeedKind.MUSIC)
            db.subscriptions().upsert(Subscription("rss", "band", "Band", uploadGapMillis = 30 * day, family = "MUSIC"))
            db.subscriptions().upsert(Subscription("rss", "slow", "Slow band", uploadGapMillis = 200 * day, family = "MUSIC"))
            db.feed().upsertAll(
                (0 until 4).map {
                    FeedItem("rss", "m$it", "band", "Band", ContentType.MUSIC, "Song $it", "m$it", publishedAtMillis = now - it * day, fetchedAtMillis = now)
                } + FeedItem("rss", "s0", "slow", "Slow band", ContentType.MUSIC, "Slow song", "s0", publishedAtMillis = now - 5 * day, fetchedAtMillis = now),
            )
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-frequency-MONTHLY"))
        onNodeWithTag("feed-filter-frequency-MONTHLY").assertExists()
        onNodeWithTag("feed-filter-frequency-RARELY").assertExists()
        onNodeWithTag("feed-filter-frequency-DAILY").assertDoesNotExist()
        onNodeWithTag("feed-filter-frequency-WEEKLY").assertDoesNotExist()
        onNodeWithTag("feed-filter-frequency-BIWEEKLY").assertDoesNotExist()
    }

    @Test fun biweeklyAndMonthlyAppearWhenOffered() = runComposeUiTest(1600, 900) {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        val day = 24 * 60 * 60 * 1000L
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "bi", "Biweekly", uploadGapMillis = 14 * day, family = "PODCAST"))
            db.subscriptions().upsert(Subscription("rss", "mo", "Monthly", uploadGapMillis = 30 * day, family = "PODCAST"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "b1", "bi", "Biweekly", ContentType.PODCAST, "Biweekly upload", "b1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("rss", "m1", "mo", "Monthly", ContentType.PODCAST, "Monthly upload", "m1", publishedAtMillis = now, fetchedAtMillis = now),
                ),
            )
        }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-frequency-BIWEEKLY"))
        onNodeWithTag("feed-filter-frequency-BIWEEKLY").assertExists()
        onNodeWithTag("feed-filter-frequency-MONTHLY").assertExists()
        onNodeWithTag("feed-filter-frequency-WEEKLY").assertDoesNotExist()
        onNodeWithTag("feed-filter-frequency-DAILY").assertDoesNotExist()
    }
}
