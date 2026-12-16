package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

// why: the library's own constants are internal to sharedLogic
private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** The Feed's highlights (docs/ui.md): the drowned subscriptions as cards above the grid below the expanded width class, a supporting pane beside it from there. */
@OptIn(ExperimentalTestApi::class)
class FeedHighlightsTest : UiTest() {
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

    @Test fun theRowShowsACardPerGroupWithItsLabelAndCounts() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Rare channels"))
        onNodeWithTag("feed-highlights").assertExists()
        onNodeWithTag("feed-highlight-RARE_CHANNELS").assertExists()
        onNodeWithTag("feed-highlight-PODCASTS").assertExists()
        onNodeWithTag("feed-highlight-RARE_CHANNELS").assertTextEquals("Rare channels", "1 work · 1 new")
        onNodeWithTag("feed-highlight-PODCASTS").assertTextEquals("Podcasts", "1 work · 1 new")
    }

    @Test fun tappingACardNarrowsTheGridAndTappingItAgainClears() = runComposeUiTest(500, 900) {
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

    @Test fun aPickSurvivesTheWindowWideningToThePaneAndNarrowingBackToTheRow() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        var shell by mutableStateOf(testShell())
        setContent { TestHost(lib, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Rare channels"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-RARE_CHANNELS").performClick()
        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true)).fetchSemanticsNodes().isEmpty() }

        shell = testShell(rail = true)

        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-section-RARE_CHANNELS"))
        onNodeWithTag("feed-highlights").assertDoesNotExist()
        onNodeWithTag("feed-highlight-section-RARE_CHANNELS").assertIsSelected()
        onNode(hasContentDescription("Hourly upload", substring = true)).assertDoesNotExist()
        onNode(hasContentDescription("Weekly upload", substring = true)).assertExists()

        shell = testShell()

        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-RARE_CHANNELS"))
        onNodeWithTag("feed-highlights-pane").assertDoesNotExist()
        onNodeWithTag("feed-highlight-RARE_CHANNELS").assertIsSelected()
        onNode(hasContentDescription("Hourly upload", substring = true)).assertDoesNotExist()
    }

    @Test fun thePaneListsEveryGroupWithItsWorksOnAnExpandedWindow() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-section-RARE_CHANNELS"))
        onNodeWithTag("feed-highlights-pane").assertExists()
        onNodeWithTag("feed-highlights").assertDoesNotExist()
        onNodeWithTag("feed-highlight-section-RARE_CHANNELS").assertTextEquals("Rare channels", "1 work · 1 new")
        onNodeWithTag("feed-highlight-section-PODCASTS").assertTextEquals("Podcasts", "1 work · 1 new")
        onNodeWithTag("feed-highlight-work-rss-weekly").assertTextEquals("Weekly", "1 new")
        onNodeWithTag("feed-highlight-work-rss-pod").assertTextEquals("Pod", "1 new")
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
    }

    @Test fun aWorkWhoseNewItemsAreAllBlurredShowsItsNameMaskedInThePane() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = false)
        runBlocking {
            lib.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
            lib.prefs.set(SfwModePref, true)
            lib.db.subscriptions().upsert(Subscription("rss", "comic", "Comic", avatar = "https://example.invalid/avatar.png", uploadGapMillis = 30 * DAY, kind = SubscriptionKind.SERIES))
            lib.db.feed().upsertAll(listOf(upload("c1", "comic", ContentType.COMIC).copy(contentRating = ContentRating.EROTICA)))
        }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-comic"))
        onNodeWithTag("feed-highlight-work-rss-comic").assertTextEquals("•••••", "1 new")
    }

    @Test fun tappingASectionHeaderNarrowsTheGridAndTappingItAgainClears() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-section-RARE_CHANNELS"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-section-RARE_CHANNELS").assertIsNotSelected().performClick()

        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-highlight-section-RARE_CHANNELS").assertIsSelected()
        onNode(hasContentDescription("Weekly upload", substring = true)).assertExists()
        onNode(hasContentDescription("Pod upload", substring = true)).assertDoesNotExist()

        onNodeWithTag("feed-highlight-section-RARE_CHANNELS").performClick()

        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-section-RARE_CHANNELS").assertIsNotSelected()
    }

    @Test fun thePaneIsAbsentOnAnExpandedWindowWithNothingDrowned() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = false)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        // why: the scaffold stays when the groups go and hides its pane, so the pane and its handle are not displayed rather than absent
        assertTrue(onAllNodes(hasTestTag("feed-highlights-pane")).fetchSemanticsNodes().all { it.boundsInRoot.isEmpty })
        assertTrue(onAllNodes(hasTestTag("feed-grid-pane-handle")).fetchSemanticsNodes().all { it.boundsInRoot.isEmpty })
        onNodeWithTag("feed-highlights").assertDoesNotExist()
    }

    @Test fun theRowIsHiddenWithNothingDrowned() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = false)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlights").assertDoesNotExist()
    }

    @Test fun theRowIsHiddenOnAnExpandedWindow() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Weekly upload", substring = true))
        onNodeWithTag("feed-highlights").assertDoesNotExist()
    }
}
