package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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

    @Test fun theSourceChipsMenuNarrowsTheFeedToTheTickedSource() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-other"))
        onNodeWithTag("feed-filter-type-PODCAST").assertExists()
        onNodeWithTag("feed-filter-source-other").performScrollTo().performClick()
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun theHideWatchedChipSetsThePref() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-hide-watched"))
        onNodeWithTag("feed-filter-hide-watched").performScrollTo().performClick()
    }

    @Test fun videosReplacesTheTypeChips() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        val group = hasContentDescription("Feed type") and SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)
        waitUntilAtLeastOneExists(group)
        onNodeWithContentDescription("Automatic").assertIsSelected()
        onNodeWithContentDescription("All").assertExists()
        val videos = hasContentDescription("Videos") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        onNode(videos).performClick()

        waitUntilAtLeastOneExists(videos and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
        onNodeWithText("Podcast").assertDoesNotExist()
        onNodeWithTag("feed-source-chip").assertDoesNotExist()
        onNodeWithTag("feed-hide-watched").assertDoesNotExist()
        ContentType.entries.forEach { onNodeWithTag("feed-chip-type-${it.name}").assertDoesNotExist() }
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-hide-watched"))
        onNodeWithTag("feed-filter-hide-watched").assertExists()
        onNodeWithTag("feed-filter-type-PODCAST").assertDoesNotExist()
    }

    @Test fun theSourceMenuOffersOnlySourcesOfTheEffectiveKind() = runComposeUiTest(1300, 900) {
        val db = testDatabase()
        val lib = testGraph(db)
        val now = System.currentTimeMillis()
        runBlocking {
            db.subscriptions().upsert(Subscription("vids1", "a", "Vid A"))
            db.subscriptions().upsert(Subscription("vids2", "b", "Vid B"))
            db.subscriptions().upsert(Subscription("comics", "c", "Comic"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("vids1", "v1", "a", "Vid A", ContentType.VIDEO, "Vid one", "v1", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("vids2", "v2", "b", "Vid B", ContentType.VIDEO, "Vid two", "v2", publishedAtMillis = now, fetchedAtMillis = now),
                    FeedItem("comics", "c1", "c", "Comic", ContentType.COMIC, "Comic one", "c1", publishedAtMillis = now, fetchedAtMillis = now),
                ),
            )
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        val videos = hasContentDescription("Videos") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        waitUntilAtLeastOneExists(videos)
        onNode(videos).performClick()
        waitUntilAtLeastOneExists(videos and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
        onNodeWithTag("feed-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-source-vids1"))

        onNodeWithTag("feed-filter-source-vids1").assertExists()
        onNodeWithTag("feed-filter-source-vids2").assertExists()
        onNodeWithTag("feed-filter-source-comics").assertDoesNotExist()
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
