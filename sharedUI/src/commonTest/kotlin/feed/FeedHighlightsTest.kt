package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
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

    private fun entry(
        id: String,
        name: String = id.replaceFirstChar { it.uppercase() },
        newItems: Int = 1,
        cover: String? = null,
        avatar: String? = null,
        frequency: UploadFrequency = UploadFrequency.WEEKLY,
        paused: Boolean = false,
        blurred: Boolean = false,
    ) = HighlightEntry(SubKey("rss", id), name, cover, newItems, newestMillis = 1, blurred = blurred, frequency = frequency, paused = paused, avatar = avatar)

    private fun group(kind: HighlightKind, entries: List<HighlightEntry>) = HighlightGroup(kind, entries, entries.size, entries.sumOf { it.newItems }, entries.mapNotNull { it.cover }.take(3))

    @Test fun theRowShowsACardPerGroupWithItsLabelAndCounts() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Videos"))
        onNodeWithTag("feed-highlights").assertExists()
        onNodeWithTag("feed-highlight-VIDEOS").assertExists()
        onNodeWithTag("feed-highlight-PODCASTS").assertExists()
        onNodeWithTag("feed-highlight-VIDEOS").assertTextEquals("Videos", "1 work · 1 new")
        onNodeWithTag("feed-highlight-PODCASTS").assertTextEquals("Podcasts", "1 work · 1 new")
    }

    @Test fun tappingACardNarrowsTheGridAndTappingItAgainClears() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Videos"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-VIDEOS").assertIsNotSelected().performClick()

        waitUntilAtLeastOneExists(hasContentDescription("Weekly upload", substring = true))
        onNodeWithTag("feed-highlight-VIDEOS").assertIsSelected()
        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertDoesNotExist()

        onNodeWithTag("feed-highlight-VIDEOS").performClick()

        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-VIDEOS").assertIsNotSelected()
    }

    @Test fun aPickSurvivesTheWindowWideningToThePaneAndNarrowingBackToTheRow() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        var shell by mutableStateOf(testShell())
        setContent { TestHost(lib, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Videos"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-VIDEOS").performClick()
        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true)).fetchSemanticsNodes().isEmpty() }

        shell = testShell(rail = true)

        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-section-VIDEOS"))
        onNodeWithTag("feed-highlights").assertDoesNotExist()
        onNodeWithTag("feed-highlight-section-VIDEOS").assertIsSelected()
        onNode(hasContentDescription("Hourly upload", substring = true)).assertDoesNotExist()
        onNode(hasContentDescription("Weekly upload", substring = true)).assertExists()

        shell = testShell()

        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-VIDEOS"))
        onNodeWithTag("feed-highlights-pane").assertDoesNotExist()
        onNodeWithTag("feed-highlight-VIDEOS").assertIsSelected()
        onNode(hasContentDescription("Hourly upload", substring = true)).assertDoesNotExist()
    }

    @Test fun thePaneListsEveryGroupWithItsWorksOnAnExpandedWindow() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-section-VIDEOS"))
        onNodeWithTag("feed-highlights-pane").assertExists()
        onNodeWithTag("feed-highlights").assertDoesNotExist()
        onNodeWithTag("feed-highlight-section-VIDEOS").assertTextEquals("Videos", "1 work · 1 new")
        onNodeWithTag("feed-highlight-section-PODCASTS").assertTextEquals("Podcasts", "1 work · 1 new")
        onNodeWithTag("feed-highlight-work-rss-weekly").assertTextEquals("Weekly", "1 new · Weekly")
        onNodeWithTag("feed-highlight-work-rss-pod").assertTextEquals("Pod", "1 new · Rarely")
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
        onNodeWithTag("feed-highlight-work-rss-comic").assertTextEquals("•••••", "1 new · Rarely")
    }

    @Test fun tappingASectionHeaderNarrowsTheGridAndTappingItAgainClears() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-section-VIDEOS"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-section-VIDEOS").assertIsNotSelected().performClick()

        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-highlight-section-VIDEOS").assertIsSelected()
        onNode(hasContentDescription("Weekly upload", substring = true)).assertExists()
        onNode(hasContentDescription("Pod upload", substring = true)).assertDoesNotExist()

        onNodeWithTag("feed-highlight-section-VIDEOS").performClick()

        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-section-VIDEOS").assertIsNotSelected()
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

    @Test fun aSectionShowsAtMostSixEntriesAndSeeAll() = runComposeUiTest(400, 1200) {
        val entries = (1..7).map { entry("w$it") }
        var picked: HighlightKind? = null
        setContent {
            TestHost(testGraph()) {
                Box(Modifier.size(360.dp, 1200.dp)) { FeedHighlightsPane(listOf(group(HighlightKind.COMICS, entries)), null, { picked = it }) }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-w1"))
        (1..6).forEach { onNodeWithTag("feed-highlight-work-rss-w$it").assertExists() }
        onNodeWithTag("feed-highlight-work-rss-w7").assertDoesNotExist()
        onNodeWithTag("feed-highlight-see-all-COMICS").assertExists()
            .assertTextEquals("See all (7)")
            .assertContentDescriptionEquals("See all Comics (7)")
            .performClick()
        assertEquals(HighlightKind.COMICS, picked)
    }

    @Test fun aNarrowPaneShowsAGridOfCoverCellsWithBadgesAndNames() = runComposeUiTest(400, 900) {
        val entries = listOf(
            entry("a", newItems = 2, frequency = UploadFrequency.WEEKLY),
            entry("hidden", newItems = 1, frequency = UploadFrequency.WEEKLY, blurred = true),
        )
        setContent {
            TestHost(testGraph()) {
                Box(Modifier.size(260.dp, 900.dp)) { FeedHighlightsPane(listOf(group(HighlightKind.COMICS, entries)), null, {}) }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-a"))
        onNodeWithTag("feed-highlight-work-rss-a").assertContentDescriptionEquals("A, 2 new, Weekly")
        onNodeWithTag("feed-highlight-work-rss-hidden").assertContentDescriptionEquals("••••••, 1 new, Weekly")
        onNodeWithText("2 new").assertExists()
        val first = onNodeWithTag("feed-highlight-art-rss-a", useUnmergedTree = true).getBoundsInRoot()
        val second = onNodeWithTag("feed-highlight-art-rss-hidden", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(first.right - first.left >= 64.dp)
        assertEquals(first.top, second.top)
    }

    @Test fun switchingToInboxHidesHighlightsAndRecentReturnsThem() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntil { onAllNodes(hasTestTag("feed-highlights")).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-highlights").assertDoesNotExist()
        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true)).fetchSemanticsNodes().isEmpty() }

        onNodeWithTag("feed-mode-recent").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights"))
        onNodeWithTag("feed-highlights").assertExists()
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
    }

    @Test fun eachKindDrawsItsTileShapeCadenceAndPausedState() = runComposeUiTest(420, 1800) {
        val groups = listOf(
            group(HighlightKind.SERIES, listOf(entry("series", frequency = UploadFrequency.WEEKLY))),
            group(HighlightKind.COMICS, listOf(entry("comic", frequency = UploadFrequency.BIWEEKLY))),
            group(HighlightKind.MUSIC, listOf(entry("music", frequency = UploadFrequency.MONTHLY))),
            group(HighlightKind.PODCASTS, listOf(entry("pod", frequency = UploadFrequency.WEEKLY))),
            group(HighlightKind.BOOKS, listOf(entry("book", frequency = UploadFrequency.MONTHLY))),
            group(HighlightKind.VIDEOS, listOf(entry("video", frequency = UploadFrequency.WEEKLY, paused = true))),
        )
        setContent {
            TestHost(testGraph()) {
                Box(Modifier.size(360.dp, 1700.dp)) { FeedHighlightsPane(groups, null, {}) }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-series"))
        fun box(id: String) = onNodeWithTag("feed-highlight-art-rss-$id", useUnmergedTree = true).getBoundsInRoot()
        fun assertSize(id: String, width: Int, height: Int) {
            val b = box(id)
            assertTrue(b.right - b.left >= (width - 1).dp && b.right - b.left <= (width + 1).dp, "$id width was ${b.right - b.left}")
            assertTrue(b.bottom - b.top >= (height - 1).dp && b.bottom - b.top <= (height + 1).dp, "$id height was ${b.bottom - b.top}")
        }
        assertSize("comic", 56, 84)
        assertSize("book", 56, 84)
        assertSize("music", 56, 56)
        assertSize("pod", 56, 56)
        assertSize("series", 96, 54)
        assertSize("video", 48, 48)
        onNodeWithTag("feed-highlight-work-rss-comic").assertContentDescriptionEquals("Comic, 1 new, Biweekly")
        onNodeWithTag("feed-highlight-work-rss-video").assertContentDescriptionEquals("Video, 1 new, Paused")
    }
}
