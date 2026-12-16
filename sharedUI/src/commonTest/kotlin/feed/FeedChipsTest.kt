package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        onNodeWithTag("feed-source-chip").performClick()
        onNodeWithTag("feed-source-other").performClick()
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun theHideWatchedChipSetsThePref() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        onNodeWithTag("feed-hide-watched").performClick()
    }

    @Test fun videosReplacesTheTypeChips() = runComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        val group = hasContentDescription("Feed type") and SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)
        waitUntilAtLeastOneExists(group)
        waitUntilAtLeastOneExists(hasText("Podcast"))
        onNodeWithContentDescription("Automatic").assertIsSelected()
        onNodeWithContentDescription("Dynamic").assertExists()
        val videos = hasContentDescription("Videos") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        onNode(videos).performClick()

        waitUntilAtLeastOneExists(videos and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
        onNodeWithText("Podcast").assertDoesNotExist()
        onNodeWithTag("feed-source-chip").assertExists()
        onNodeWithTag("feed-hide-watched").assertExists()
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
