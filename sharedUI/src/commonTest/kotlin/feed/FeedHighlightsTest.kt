package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.AlsoNewPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.publish
import kotlinx.coroutines.runBlocking
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// why: the library's own constants are internal to sharedLogic
private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** The Feed's highlights (docs/ui.md): the drowned subscriptions, a card per work: in a row above the grid below the expanded width class, in a supporting pane beside it from there. */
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
            lib.publish(items)
        }
    }

    private var systemBack: () -> Unit = {}

    @Composable
    private fun SystemBack(content: @Composable () -> Unit) {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
        val input = remember { DirectNavigationEventInput() }
        DisposableEffect(dispatcher) {
            dispatcher?.addInput(input)
            onDispose { dispatcher?.removeInput(input) }
        }
        systemBack = { input.backCompleted() }
        content()
    }

    private fun entry(
        id: String,
        name: String = id.replaceFirstChar { it.uppercase() },
        newItems: Int = 1,
        cover: String? = null,
        avatar: String? = null,
        paused: Boolean = false,
        blurred: Boolean = false,
    ) = HighlightEntry(SubKey("rss", id), name, cover, newItems, newestMillis = 1, blurred = blurred, paused = paused, avatar = avatar)

    @Test fun theRowShowsACardPerWorkWithItsNameAndWhatIsNew() = runComposeUiTest(700, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasText("Also new"))
        onNodeWithTag("feed-highlights").assertExists()
        onNodeWithTag("feed-highlight-work-rss-weekly").assertTextEquals("Weekly", "1 new video")
        onNodeWithTag("feed-highlight-work-rss-pod").assertTextEquals("Pod", "1 new episode")
    }

    private fun ComposeUiTest.awaitScope(shown: String, hidden: String) {
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-group-publisher/rss/$shown"))
        waitUntil { onAllNodes(hasTestTag("feed-inbox-group-publisher/rss/$hidden")).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-mode-inbox").assertIsOn()
    }

    @Test fun tappingACardOpensTheInboxOnItsWorkAndBackReturns() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { SystemBack { FeedScreen({}, onOpenSubscriptions = {}) } } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-weekly"))
        onNodeWithTag("feed-highlight-work-rss-weekly").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()

        awaitScope("weekly", hidden = "pod")
        // why: the hourly channel is a video channel too, so the scope is not all of Videos and the row must not say so
        onNodeWithTag("feed-media-custom").assertIsSelected()
        onNodeWithTag("feed-media-all").assertIsNotSelected()
        onNodeWithTag("feed-highlights").assertDoesNotExist()
        onNodeWithTag("feed-inbox-mark-all").assertTextEquals("Mark seen: Weekly")

        runOnIdle { systemBack() }

        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-weekly"))
        onNodeWithTag("feed-media-all").assertIsSelected()
        onNodeWithTag("feed-media-custom").assertDoesNotExist()
        onNodeWithTag("feed-mode-recent").assertIsOn()
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
    }

    @Test fun removingTheHighlightsChipShowsTheWholeInbox() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-weekly"))
        onNodeWithTag("feed-highlight-work-rss-weekly").performClick()
        awaitScope("weekly", hidden = "pod")

        onNodeWithTag("feed-active-highlight-VIDEOS").performClick()

        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-group-publisher/rss/pod"))
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-group-publisher/rss/hourly"))
    }

    @Test fun aSeenHighlightLeavesTheRow() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-pod"))

        runBlocking { lib.inbox.acknowledgeGroup(InboxGroupKey.Publisher("rss", "pod")) }
        // why: the highlights read a change a second after it, as the Feed does
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasTestTag("feed-highlight-work-rss-pod")).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-highlight-work-rss-weekly").assertExists()

        runBlocking { lib.inbox.acknowledgeGroup(InboxGroupKey.Publisher("rss", "weekly")) }
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasTestTag("feed-highlights")).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun olderPendingEntriesLeadToTheInbox() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = false)
        val old = now - 60 * DAY
        runBlocking { lib.publish(listOf(upload("h0", "hourly").copy(publishedAtMillis = old, fetchedAtMillis = old))) }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-older"))
        onNodeWithTag("feed-inbox-older").assertTextEquals("1 group with older items in the Inbox").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-group-publisher/rss/hourly"))
        onNodeWithTag("feed-inbox-older").assertDoesNotExist()
    }

    @Test fun olderPendingEntriesLeadToTheInboxWhileTheEditorTakesThePane() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        val old = now - 60 * DAY
        runBlocking { lib.publish(listOf(upload("h0", "hourly").copy(publishedAtMillis = old, fetchedAtMillis = old))) }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-weekly"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        // why: the pane ended with the line, and the editor has the pane now
        waitUntil { onAllNodes(hasTestTag("feed-highlights-pane")).fetchSemanticsNodes().isEmpty() }
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-older"))
        onNodeWithTag("feed-inbox-older").assertTextEquals("1 group with older items in the Inbox").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-group-publisher/rss/hourly"))
    }

    @Test fun thePaneShowsACardPerWorkOnAnExpandedWindow() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-weekly"))
        onNodeWithTag("feed-highlights-pane").assertExists()
        onNodeWithTag("feed-highlights").assertDoesNotExist()
        onNodeWithText("Also new").assertExists()
        onNodeWithTag("feed-highlight-work-rss-weekly").assertTextEquals("Weekly", "1 new video")
        onNodeWithTag("feed-highlight-work-rss-pod").assertTextEquals("Pod", "1 new episode")
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
    }

    @Test fun thePaneLeadsToTheWholeInbox() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights-inbox"))
        onNodeWithTag("feed-highlights-inbox").performClick()

        listOf("hourly", "weekly", "pod").forEach { waitUntilAtLeastOneExists(hasTestTag("feed-inbox-group-publisher/rss/$it")) }
        onNodeWithTag("feed-mode-inbox").assertIsOn()
    }

    @Test fun closingThePaneHidesItUntilTheOverflowBringsItBack() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights-close"))
        onNodeWithTag("feed-highlights-close").performClick()
        waitUntil { onAllNodes(hasTestTag("feed-highlights-pane")).fetchSemanticsNodes().all { it.boundsInRoot.isEmpty } }
        assertEquals(false, runBlocking { lib.prefs.prefValue(AlsoNewPref) })

        onNodeWithContentDescription("More options").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-also-new-switch"))
        onNodeWithTag("feed-also-new-switch").assertIsOff().performClick()

        waitUntil { onAllNodes(hasTestTag("feed-highlight-work-rss-weekly")).fetchSemanticsNodes().any { !it.boundsInRoot.isEmpty } }
        assertEquals(true, runBlocking { lib.prefs.prefValue(AlsoNewPref) })
    }

    @Test fun theFiltersTurnSfwModeOnAndTheBarHasNoSfwControl() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = false)
        runBlocking { lib.prefs.set(MaxContentRatingPref, ContentRating.EROTICA) }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        // why: a card has a menu of its own, under the bar's
        onAllNodes(hasContentDescription("More options")).onFirst().performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-also-new-switch"))
        onNodeWithTag("sfw-item").assertDoesNotExist()
        onNodeWithTag("feed-also-new-switch").performClick()
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("sfw-filter-switch"))
        onNodeWithTag("sfw-filter-switch").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-active-sfw"))
        onNodeWithTag("sfw-toggle").assertDoesNotExist()
        assertEquals(true, runBlocking { lib.prefs.prefValue(SfwModePref) })
    }

    @Test fun theInboxOffersNoAlsoNewInTheOverflow() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-mode-inbox"))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-group-publisher/rss/weekly"))
        // why: every group's card has a menu of its own, under the bar's
        onAllNodes(hasContentDescription("More options")).onFirst().performClick()
        waitUntilAtLeastOneExists(hasText("Refresh all"))
        onNodeWithTag("feed-also-new-switch").assertDoesNotExist()
    }

    @Test fun aHiddenAlsoNewLeavesNoRowOnANarrowWindow() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        runBlocking { lib.prefs.set(AlsoNewPref, false) }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Weekly upload", substring = true))
        onNodeWithTag("feed-highlights").assertDoesNotExist()
    }

    @Test fun aWorkWhoseNewItemsAreAllBlurredShowsItsNameMaskedInThePane() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = false)
        runBlocking {
            lib.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
            lib.prefs.set(SfwModePref, true)
            lib.db.subscriptions().upsert(Subscription("rss", "comic", "Comic", avatar = "https://example.invalid/avatar.png", uploadGapMillis = 30 * DAY, kind = SubscriptionKind.SERIES))
            lib.publish(listOf(upload("c1", "comic", ContentType.COMIC).copy(contentRating = ContentRating.EROTICA)))
        }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-comic"))
        onNodeWithTag("feed-highlight-work-rss-comic").assertTextEquals("•••••", "1 new chapter")
    }

    @Test fun seeAllOpensTheInboxOnEveryWorkOfItsKind() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        runBlocking {
            lib.db.subscriptions().upsert(Subscription("rss", "monthly", "Monthly", uploadGapMillis = 30 * DAY))
            lib.publish(listOf(upload("m1", "monthly")))
        }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-see-all-VIDEOS"))
        onNodeWithTag("feed-highlight-see-all-VIDEOS").performClick()

        awaitScope("weekly", hidden = "pod")
        onNodeWithTag("feed-inbox-group-publisher/rss/monthly").assertExists()
        waitUntil { onAllNodes(hasTestTag("feed-highlights-pane")).fetchSemanticsNodes().all { it.boundsInRoot.isEmpty } }
    }

    @Test fun aPaneCardOpensTheInboxOnItsOneWorkAndNamesIt() = runComposeUiTest(1300, 900) {
        val lib = seeded(drowned = true)
        runBlocking {
            lib.db.subscriptions().upsert(Subscription("rss", "monthly", "Monthly", uploadGapMillis = 30 * DAY))
            lib.publish(listOf(upload("m1", "monthly")))
        }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-monthly"))
        onNodeWithTag("feed-highlight-work-rss-monthly").performClick()

        awaitScope("monthly", hidden = "weekly")
        waitUntilAtLeastOneExists(hasTestTag("feed-inbox-mark-all") and hasText("Mark seen: Monthly"))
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

    @Test fun aKindShowsAtMostSixWorksAndSeeAll() = runComposeUiTest(400, 1200) {
        val entries = (1..7).map { entry("w$it") }
        var opened: Pair<HighlightKind, SubKey?>? = null
        setContent {
            TestHost(testGraph()) {
                Box(Modifier.size(360.dp, 1200.dp)) { FeedHighlightsPane(listOf(HighlightGroup(HighlightKind.COMICS, entries)), { kind, work -> opened = kind to work }, onOpenInbox = {}, onHide = {}) }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-w1"))
        (1..6).forEach { onNodeWithTag("feed-highlight-work-rss-w$it").assertExists() }
        onNodeWithTag("feed-highlight-work-rss-w7").assertDoesNotExist()
        onNodeWithTag("feed-highlight-see-all-COMICS").assertTextEquals("See all Comics (7)").performClick()
        assertEquals(HighlightKind.COMICS to null, opened)
        onNodeWithTag("feed-highlight-work-rss-w2").performClick()
        assertEquals(HighlightKind.COMICS to SubKey("rss", "w2"), opened)
    }

    @Test fun switchingToInboxHidesHighlightsAndRecentReturnsThem() = runComposeUiTest(500, 900) {
        val lib = seeded(drowned = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-mode-inbox").performClick()
        waitUntil { onAllNodes(hasTestTag("feed-highlights")).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-highlights").assertDoesNotExist()
        // why: the Inbox names the same upload on its card's button, so only one outside its list would be Recent's
        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true) and !hasAnyAncestor(hasTestTag("feed-inbox-list"))).fetchSemanticsNodes().isEmpty() }

        onNodeWithTag("feed-mode-recent").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights"))
        onNodeWithTag("feed-highlights").assertExists()
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
    }

    @Test fun eachKindDrawsItsCoverShapeAndSaysWhatIsNew() = runComposeUiTest(420, 1800) {
        val groups = listOf(
            HighlightGroup(HighlightKind.SERIES, listOf(entry("series", newItems = 2))),
            HighlightGroup(HighlightKind.COMICS, listOf(entry("comic"))),
            HighlightGroup(HighlightKind.MUSIC, listOf(entry("music"))),
            HighlightGroup(HighlightKind.PODCASTS, listOf(entry("pod"))),
            HighlightGroup(HighlightKind.BOOKS, listOf(entry("book"))),
            HighlightGroup(HighlightKind.AUDIOBOOKS, listOf(entry("audiobook"))),
            HighlightGroup(HighlightKind.VIDEOS, listOf(entry("video", paused = true))),
        )
        setContent {
            TestHost(testGraph()) {
                Box(Modifier.size(360.dp, 1700.dp)) { FeedHighlightsPane(groups, { _, _ -> }, onOpenInbox = {}, onHide = {}) }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-work-rss-series"))
        fun size(id: String) = onNodeWithTag("feed-highlight-art-rss-$id", useUnmergedTree = true).getBoundsInRoot().let { (it.right - it.left).value.roundToInt() to (it.bottom - it.top).value.roundToInt() }
        listOf("series", "comic", "book").forEach { assertEquals(56 to 80, size(it), it) }
        listOf("music", "pod", "audiobook", "video").forEach { assertEquals(80 to 80, size(it), it) }
        mapOf(
            "series" to "2 new episodes",
            "comic" to "1 new chapter",
            "music" to "1 new release",
            "pod" to "1 new episode",
            "book" to "1 new volume",
            "audiobook" to "1 new part",
            "video" to "1 new video · Paused",
        ).forEach { (id, fresh) -> onNodeWithTag("feed-highlight-work-rss-$id").assertTextEquals(id.replaceFirstChar { it.uppercase() }, fresh) }
    }
}
