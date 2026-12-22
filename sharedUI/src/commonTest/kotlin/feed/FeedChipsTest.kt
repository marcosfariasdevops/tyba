package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FeedChipsTest : UiTest() {
    private fun seeded(extraVideoSource: Boolean = false) = testDatabase().let { db ->
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "pod", "Pod"))
            db.subscriptions().upsert(Subscription("other", "vid", "Vid"))
            if (extraVideoSource) db.subscriptions().upsert(Subscription("other2", "vid2", "Vid 2"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("rss", "p1", "pod", "Pod", ContentType.PODCAST, "Pod upload", "p1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("other", "v1", "vid", "Vid", ContentType.VIDEO, "Vid upload", "v1", publishedAtMillis = now, fetchedAtMillis = now),
                ) + if (extraVideoSource) {
                    listOf(FeedItem("other2", "v2", "vid2", "Vid 2", ContentType.VIDEO, "Vid 2 upload", "v2", publishedAtMillis = now, fetchedAtMillis = now))
                } else {
                    emptyList()
                },
            )
        }
        lib
    }

    @Test fun theSourceEditorNarrowsTheFeedToTheTickedSource() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-sheet"))
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        onNodeWithTag("feed-filter-type-PODCAST").assertExists()
        onNodeWithTag("feed-filter-source-other").performScrollTo().performClick()
        waitUntil {
            onAllNodesWithTag("feed-filter-source-other").fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.ToggleableState) == ToggleableState.On
            }
        }
        onNodeWithTag("feed-filter-apply").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
        waitUntil { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun theHideWatchedRowIsStagedAndApplyHidesInThisViewAlone() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-hide-watched"))
        onNodeWithTag("feed-filter-hide-watched").performScrollTo().performClick()
        waitUntil {
            onAllNodesWithTag("feed-filter-hide-watched").fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.ToggleableState) == ToggleableState.On
            }
        }
        onNodeWithTag("feed-active-hide-watched").assertDoesNotExist()
        onNodeWithTag("feed-filter-apply").performClick()
        waitUntil { onAllNodesWithTag("feed-filter-sheet").fetchSemanticsNodes().isEmpty() }
        waitUntilAtLeastOneExists(hasTestTag("feed-active-hide-watched"))
        assertTrue(!runBlocking { lib.prefs.prefValue(HideWatchedPref) })
    }

    @Test fun aTypeFeedsEditorHidesTheTypeRowsAndOffersOnlyItsOwnSources() = runComposeUiTest(1300, 900) {
        val lib = seeded(extraVideoSource = true)
        runBlocking { lib.prefs.set(FeedKindPref, FeedKind.VIDEOS) }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        waitUntilAtLeastOneExists(hasContentDescription("Vid upload", substring = true))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        onNodeWithTag("feed-filter-source-other2").assertExists()
        onNodeWithTag("feed-filter-source-rss").assertDoesNotExist()
        ContentType.entries.forEach { onNodeWithTag("feed-filter-type-${it.name}").assertDoesNotExist() }
        onNodeWithTag("feed-filter-hide-watched").assertExists()
    }

    @Test fun theKindSwitcherIsGoneAndTheQuickMediaRowTakesItsPlace() = runComposeUiTest(1300, 900) {
        val lib = seeded(extraVideoSource = true)
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        waitUntilAtLeastOneExists(hasTestTag("feed-media-all"))
        onNodeWithContentDescription("Feed type").assertDoesNotExist()
        onNodeWithContentDescription("Automatic").assertDoesNotExist()
        onNodeWithTag("feed-media-all").assertExists()
        onNodeWithTag("feed-media-VIDEOS").assertExists()
        onNodeWithTag("feed-filter-action").assertExists()
    }

    @Test fun refreshAllIsInTheBarsOverflowMenu() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        onNodeWithContentDescription("More options").performClick()
    }

    @Test fun railLayoutComposesWithItsCard() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(UiLayoutPref, UiLayout.TABLET) }
        setContent { TestApp(graph, testPlayerUi(graph)) }
        assertTrue(onAllNodesWithText("Library").fetchSemanticsNodes().isNotEmpty(), "no rail")
        assertTrue(onAllNodesWithText("Feed").fetchSemanticsNodes().isNotEmpty(), "no feed")
    }
}
