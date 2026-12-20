package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.windowInfo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.help_for
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue

/** #1321: the Feed's filter panel is a bottom sheet below the expanded width class and a side pane from it. */
@OptIn(ExperimentalTestApi::class)
class FeedFilterPanelTest : UiTest() {
    private val hour = 3_600_000L
    private val day = 24 * hour

    private fun seeded() = testDatabase().let { db ->
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "pod", "Pod"))
            db.subscriptions().upsert(Subscription("other", "vid", "Vid"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "p1", "pod", "Pod", ContentType.PODCAST, "Pod upload", "p1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("other", "v1", "vid", "Vid", ContentType.VIDEO, "Vid upload", "v1", publishedAtMillis = now, fetchedAtMillis = now),
                ),
            )
        }
        lib
    }

    private fun upload(now: Long, id: String, creator: String, type: ContentType = ContentType.VIDEO) = FeedItem("rss", id, creator, creator, type, "${creator.replaceFirstChar { it.uppercase() }} upload", id, publishedAtMillis = now, fetchedAtMillis = now)

    private fun highlights(drowned: Boolean = true) = testGraph(testDatabase()).also { lib ->
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            lib.db.subscriptions().upsert(Subscription("rss", "hourly", "Hourly", uploadGapMillis = hour))
            val items = mutableListOf(upload(now, "h1", "hourly"))
            if (drowned) {
                lib.db.subscriptions().upsert(Subscription("rss", "weekly", "Weekly", uploadGapMillis = 7 * day))
                lib.db.subscriptions().upsert(Subscription("rss", "pod", "Pod", uploadGapMillis = 30 * day))
                items += listOf(upload(now, "w1", "weekly"), upload(now, "p1", "pod", ContentType.PODCAST))
            }
            lib.db.feed().upsertAll(items)
        }
    }

    private fun mediumShell() = Shell(
        Navigator(NavState(), Overlays(PlayerSheet())),
        NavigationSuiteType.ShortNavigationBarCompact,
        windowInfo(700, 800),
    )

    @Test fun compactSheetShowsThePanelAndShowResultsHidesItKeepingTheEdit() = runComposeUiTest(411, 891) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        onNode(hasText("Filters") and hasAnyAncestor(hasTestTag("feed-filter-sheet")), useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-filter-show-results").assertExists()
        onNodeWithText("Show results").assertExists()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        onNodeWithTag("feed-filter-source-other").performScrollTo().performClick()
        onNodeWithTag("feed-filter-show-results").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-filter-sheet").assertDoesNotExist()
        waitUntil { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun onACompactWindowTheFilterActionIsAnIconButtonAndSelectedWhileOpen() = runComposeUiTest(411, 891) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasContentDescription("Filters"))
        action.assertIsNotSelected()
        onNodeWithText("Filters").assertDoesNotExist()
        action.performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        onNodeWithTag("feed-filter-action").assertIsSelected()
        onNodeWithTag("feed-filter-show-results").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-filter-action").assertIsNotSelected()
    }

    @Test fun fromMediumTheFilterActionIsALabelledButtonAndSelectedWhileOpen() = runComposeUiTest(700, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = mediumShell()) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        val action = onNodeWithTag("feed-filter-action")
        action.assert(hasText("Filters"))
        action.assertIsNotSelected()
        onNodeWithText("Filters").assertExists()
        action.performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        onNodeWithTag("feed-filter-action").assertIsSelected()
    }

    @Test fun theHideFinishedRowShowsItsLabelAndHelp() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-hide-watched"))
        onNodeWithText("Hide finished").assertExists()
        onNodeWithText("Hide watched").assertDoesNotExist()
        val help = runBlocking { getString(CoreRes.string.help_for, "Hide finished") }
        onNodeWithContentDescription(help).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("help-text").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(
            "Hides items you finished: a video or episode watched to the end or marked watched, a comic chapter or book read to the end, an audiobook's last part. Live streams never count as finished.",
        ).assertExists()
    }

    @Test fun aSourceRowShowsItsSourceIconBesideTheName() = runComposeUiTest(1440, 900) {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.extensions().insertRepos(listOf(Repo("https://r.example/index.json", "k")))
            val manifest = """{"id":"rss","name":"RSS","version":"1","minApi":"2.0.0","audience":"general","domains":[],"capabilities":[],"icon":"data:image/png;base64,iVBORw0KGgoA"}"""
            db.extensions().upsertInstalled(InstalledExtension("rss", "https://r.example/index.json", "RSS", "1", manifest, "", "sig", 0))
            db.subscriptions().upsert(Subscription("rss", "pod", "Pod"))
            db.subscriptions().upsert(Subscription("other", "vid", "Vid"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "p1", "pod", "Pod", ContentType.PODCAST, "Pod upload", "p1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("other", "v1", "vid", "Vid", ContentType.VIDEO, "Vid upload", "v1", publishedAtMillis = now, fetchedAtMillis = now),
                ),
            )
        }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-rss"))
        waitUntil {
            onAllNodes(
                hasContentDescription("Podcast / RSS") and hasAnyAncestor(hasTestTag("feed-filter-source-rss")),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        onNode(
            hasText("Podcast / RSS") and hasAnyAncestor(hasTestTag("feed-filter-source-rss")),
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test fun theInspectCustomActionOnATypeRowOpensTheChannelsDialogOfferingExclusion() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        val inspect = runBlocking { getString(CoreRes.string.groups_channels) }
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performCustomAccessibilityActionWithLabel(inspect)
        waitUntil { onAllNodesWithTag("chip-channels-dialog").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("chip-tag-action").assertExists()
        onNodeWithText("Exclude from Feed").assertExists()
        onNodeWithTag("chip-tag-action").performClick()
        waitUntil {
            onAllNodesWithTag("feed-filter-type-PODCAST").fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.StateDescription) == "Excluded"
            }
        }
    }

    @Test fun onAnExpandedWindowTheFilterPaneReplacesHighlightsAndClosingRestoresThePick() = runComposeUiTest(1440, 900) {
        val lib = highlights()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-highlight-section-VIDEOS"))
        waitUntilAtLeastOneExists(hasContentDescription("Hourly upload", substring = true))
        onNodeWithTag("feed-highlight-section-VIDEOS").performClick()
        waitUntil { onAllNodes(hasContentDescription("Hourly upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        waitUntil { onAllNodesWithTag("feed-highlights-pane").fetchSemanticsNodes().isEmpty() }
        onNode(hasText("Filters") and hasAnyAncestor(hasTestTag("feed-filter-pane")), useUnmergedTree = true).assertExists()
        onNodeWithTag("feed-filter-close").assertExists()
        onNodeWithContentDescription("Close filters").assertExists()
        onNodeWithTag("feed-filter-close").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-highlights-pane"))
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("feed-highlight-section-VIDEOS").assertIsSelected()
        onNode(hasContentDescription("Hourly upload", substring = true)).assertDoesNotExist()
        onNode(hasContentDescription("Weekly upload", substring = true)).assertExists()
    }

    @Test fun closingTheFilterPaneInTheUnifiedLayoutLeavesOnlyTheGrid() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        setContent { TestHost(lib, shell = testShell(rail = true)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Vid upload", substring = true))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        onNodeWithTag("feed-filter-close").performClick()
        waitUntil {
            onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().all { it.boundsInRoot.isEmpty } &&
                onAllNodesWithTag("feed-highlights-pane").fetchSemanticsNodes().all { it.boundsInRoot.isEmpty }
        }
        assertTrue(onAllNodesWithTag("feed-grid-pane-handle").fetchSemanticsNodes().all { it.boundsInRoot.isEmpty })
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun resizingFromExpandedToCompactWhileOpenShowsTheSheetWithTheSameSelection() = runComposeUiTest(1440, 900) {
        val lib = seeded()
        var shell by mutableStateOf(testShell(rail = true))
        setContent { TestHost(lib, shell = shell) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-pane"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-type-PODCAST"))
        fun state(value: String) = waitUntil {
            onAllNodesWithTag("feed-filter-type-PODCAST").fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.StateDescription) == value
            }
        }
        state("Off")
        onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performClick()
        state("Included")
        shell = testShell()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        waitUntil { onAllNodesWithTag("feed-filter-pane").fetchSemanticsNodes().isEmpty() }
        state("Included")
        onNodeWithTag("feed-filter-show-results").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
        waitUntil { onAllNodes(hasContentDescription("Vid upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Pod upload", substring = true)).assertExists()
    }
}
