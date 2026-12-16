package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.FeedScreen
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

// why: the library's own constants are internal to sharedLogic
private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** The Feed's highlights row (docs/ui.md): the drowned subscriptions as cards above the grid below the expanded width class. */
@OptIn(ExperimentalTestApi::class)
class FeedHighlightsTest {
    private val now = System.currentTimeMillis()

    private fun upload(id: String, creator: String, type: ContentType = ContentType.VIDEO) = FeedItem("rss", id, creator, creator, type, "${creator.replaceFirstChar { it.uppercase() }} upload", id, publishedAtMillis = now, fetchedAtMillis = now)

    private fun seeded(drowned: Boolean) = testGraph(testDatabase()).also { lib ->
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            lib.db.subscriptions().upsert(Subscription("rss", "hourly", "Hourly", uploadGapMillis = HOUR))
            val items = mutableListOf(upload("h1", "hourly"))
            if (drowned) {
                lib.db.subscriptions().upsert(Subscription("rss", "weekly", "Weekly", uploadGapMillis = 7 * DAY))
                lib.db.subscriptions().upsert(Subscription("rss", "pod", "Pod", uploadGapMillis = 30 * DAY))
                items += listOf(upload("w1", "weekly"), upload("p1", "pod", ContentType.PODCAST))
            }
            lib.db.feed().upsertAll(items)
        }
    }

    @Test fun theRowShowsACardPerGroupWithItsLabelAndCounts() = runDesktopComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Rare channels"))
        onNodeWithTag("feed-highlights").assertExists()
        onNodeWithTag("feed-highlight-RARE_CHANNELS").assertExists()
        onNodeWithTag("feed-highlight-PODCASTS").assertExists()
        onNodeWithTag("feed-highlight-RARE_CHANNELS").assertTextEquals("Rare channels", "1 work · 1 new")
        onNodeWithTag("feed-highlight-PODCASTS").assertTextEquals("Podcasts", "1 work · 1 new")
    }

    @Test fun tappingACardNarrowsTheGridAndTappingItAgainClears() = runDesktopComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Rare channels"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-RARE_CHANNELS").assertIsNotSelected().performClick()

        waitUntilAtLeastOneExists(hasContentDescription("Weekly upload", substring = true))
        onNodeWithTag("feed-highlight-RARE_CHANNELS").assertIsSelected()
        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertDoesNotExist()

        onNodeWithTag("feed-highlight-RARE_CHANNELS").performClick()

        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-RARE_CHANNELS").assertIsNotSelected()
    }

    @Test fun aPickEndsWhenTheWindowWidensAndTheRowHides() = runDesktopComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        var shell by mutableStateOf(testShell())
        setContent { TestHost(lib, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Rare channels"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-RARE_CHANNELS").performClick()
        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true)).fetchSemanticsNodes().isEmpty() }

        shell = testShell(rail = true)

        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        waitUntilAtLeastOneExists(hasContentDescription("Pod upload", substring = true))
        onNodeWithTag("feed-highlights").assertDoesNotExist()
    }

    @Test fun theRowIsHiddenWithNothingDrowned() = runDesktopComposeUiTest(500, 900) {
        val lib = seeded(drowned = false)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlights").assertDoesNotExist()
    }

    @Test fun theRowIsHiddenOnAnExpandedWindow() = runDesktopComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Weekly upload", substring = true))
        onNodeWithTag("feed-highlights").assertDoesNotExist()
    }
}
