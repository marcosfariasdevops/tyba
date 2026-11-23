package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.ComposeUiTest
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.setDensity
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val DAY = 24 * 60 * 60 * 1000L

@OptIn(ExperimentalTestApi::class)
class FeedScrollTest {
    private val now = System.currentTimeMillis()
    private val db = testDatabase()
    private val lib = testLibrary(db)

    init {
        runBlocking {
            lib.setDensity(LayoutScreen.FEED, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
            db.feed().upsertAll((0 until 40).map {
                FeedItem("rss", "i$it", "c1", "Alpha", ContentType.VIDEO, "Video $it", "u$it", publishedAtMillis = now - 3 * DAY - it * 1_000L, fetchedAtMillis = now)
            })
        }
    }

    // why: a card merges its text into one content description
    private fun card(title: String) = hasContentDescription(title, substring = true)

    private fun ComposeUiTest.showFeed() {
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}) } }
        // why: the feed query runs on Room's IO dispatcher, which waitForIdle does not track
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Video 0")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun addFresh() = runBlocking {
        db.feed().upsertAll(listOf(FeedItem("rss", "fresh", "c1", "Alpha", ContentType.VIDEO, "Fresh upload", "uf", publishedAtMillis = now, fetchedAtMillis = now)))
    }

    @Test fun newerItemsScrollIntoViewForAReaderAtTheTop() = runComposeUiTest {
        showFeed()
        addFresh()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Fresh upload")).fetchSemanticsNodes().isNotEmpty() }
        onNode(card("Fresh upload")).assertIsDisplayed()
    }

    @Test fun aReaderMidFeedStaysWhereTheyAre() = runComposeUiTest {
        showFeed()
        onNode(hasScrollToIndexAction()).performScrollToIndex(25)
        waitForIdle()
        addFresh()
        Thread.sleep(1_000)
        waitForIdle()
        assertTrue(onAllNodes(card("Fresh upload")).fetchSemanticsNodes().isEmpty())
        onNode(card("Video 24")).assertIsDisplayed()
    }

    @Test fun anImportGoesToTheNewestItems() = runComposeUiTest {
        showFeed()
        onNode(hasScrollToIndexAction()).performScrollToIndex(25)
        waitForIdle()
        runBlocking { lib.subscriptions.importAll(listOf(Subscription("rss", "c2", "Beta"))) }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Video 0")).fetchSemanticsNodes().isNotEmpty() }
        onNode(card("Video 0")).assertIsDisplayed()
    }

    @Test fun searchFiltersTheFeedAndHandsAMissToTheSources() = runComposeUiTest {
        val sent = mutableListOf<String>()
        setContent { TestHost(lib) { FeedScreen(lib, onOpenSubscriptions = {}, onSearchSources = { sent += it }) } }
        val field = hasSetTextAction()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(field).fetchSemanticsNodes().isNotEmpty() }
        // why: the bar's field opens the search view; the view's own field is the last one
        onAllNodes(field).onLast().performClick()
        waitForIdle()
        onAllNodes(field).onLast().performTextInput("video 7")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(card("Video 1")).fetchSemanticsNodes().isEmpty() }
        onNode(card("Video 7")).assertExists()
        onAllNodes(field).onLast().performTextReplacement("video 7x")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Nothing in the feed matches", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasText("Search your sources")).onLast().performClick()
        assertEquals(listOf("video 7x"), sent)
    }
}
