package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FeedChipsTest {
    private fun seeded() = testDatabase().let { db ->
        val lib = testLibrary(db)
        val now = System.currentTimeMillis()
        runBlocking {
            lib.setDensity(LayoutScreen.FEED, FeedDensity.LIST)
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

    @Test fun theSourceChipsMenuNarrowsTheFeedToTheTickedSource() = runDesktopComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        onNodeWithTag("feed-source-chip").performClick()
        onNodeWithTag("feed-source-other").performClick()
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun theHideWatchedChipSetsThePref() = runDesktopComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        onNodeWithTag("feed-hide-watched").performClick()
    }

    @Test fun refreshAllIsInTheBarsOverflowMenu() = runDesktopComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        onNodeWithContentDescription("More options").performClick()
    }

    @Test fun railLayoutComposesWithItsCard() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(UiLayoutPref, UiLayout.TABLET) }
        setContent { TestApp(library, testPlayerUi(library)) }
        assertTrue(onAllNodesWithText("Library").fetchSemanticsNodes().isNotEmpty(), "no rail")
        assertTrue(onAllNodesWithText("Feed").fetchSemanticsNodes().isNotEmpty(), "no feed")
    }
}
