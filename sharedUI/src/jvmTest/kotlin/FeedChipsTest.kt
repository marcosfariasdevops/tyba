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
        // why: the seeded rows arrive from Room's IO dispatcher, which waitForIdle does not track
        waitUntilAtLeastOneExists(hasContentDescription("Pod upload", substring = true), 15_000)
        onNodeWithTag("feed-source-chip").performClick()
        waitUntilAtLeastOneExists(hasTestTag("feed-source-other"), 15_000)
        onNodeWithTag("feed-source-other").performClick()
        // why: the feed query reruns on Room's IO dispatcher, which waitForIdle does not track
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasContentDescription("Pod upload", substring = true)).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Vid upload", substring = true)).assertExists()
    }

    @Test fun theHideWatchedChipSetsThePref() = runDesktopComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-hide-watched"), 15_000)
        onNodeWithTag("feed-hide-watched").performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { lib.pref(HideWatchedPref).first() } }
    }

    @Test fun refreshAllIsInTheBarsOverflowMenu() = runDesktopComposeUiTest(1300, 900) {
        val lib = seeded()
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("More options"), 15_000)
        onNodeWithContentDescription("More options").performClick()
        waitUntilAtLeastOneExists(hasText("Refresh all"), 15_000)
    }

    @Test fun railLayoutComposesWithItsCard() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(UiLayoutPref, UiLayout.TABLET) }
        setContent { App(library, testPlayerUi(library)) }
        // why: the layout comes from a pref read on Room's IO dispatcher, which waitForIdle does not track
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithText("Library").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(onAllNodesWithText("Library").fetchSemanticsNodes().isNotEmpty(), "no rail")
        assertTrue(onAllNodesWithText("Feed").fetchSemanticsNodes().isNotEmpty(), "no feed")
    }
}
