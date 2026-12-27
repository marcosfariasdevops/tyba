package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val DAY = 24 * 60 * 60 * 1000L

@OptIn(ExperimentalTestApi::class)
class FeedScrollTest : UiTest() {
    private val threads = TestThreads()
    private val now = System.currentTimeMillis()
    private val db = testDatabase()
    private val lib = testGraph(db)

    @AfterTest fun closeThreads() = threads.close()

    init {
        runBlocking {
            lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
            db.feed().upsertAll(
                (0 until 40).map {
                    FeedItem("rss", "i$it", "c1", "Alpha", ContentType.VIDEO, "Video $it", "u$it", publishedAtMillis = now - 3 * DAY - it * 1_000L, fetchedAtMillis = now)
                },
            )
        }
    }

    // why: a card merges its text into one content description
    private fun card(title: String) = hasContentDescription(title, substring = true)

    private fun ComposeUiTest.showFeed() {
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
    }

    private fun addFresh() = runBlocking {
        db.feed().upsertAll(listOf(FeedItem("rss", "fresh", "c1", "Alpha", ContentType.VIDEO, "Fresh upload", "uf", publishedAtMillis = now, fetchedAtMillis = now)))
    }

    @Test fun newerItemsScrollIntoViewForAReaderAtTheTop() = runComposeUiTest {
        showFeed()
        addFresh()
        waitUntil(timeoutMillis = 15_000) { onAllNodes(card("Fresh upload")).fetchSemanticsNodes().isNotEmpty() }
        onNode(card("Fresh upload")).assertIsDisplayed()
    }

    @Test fun aReaderMidFeedStaysWhereTheyAre() = runComposeUiTest {
        showFeed()
        onNode(hasScrollToIndexAction()).performScrollToIndex(25)
        waitForIdle()
        addFresh()
        threads.run { delay(1_000) }
        waitForIdle()
        assertTrue(onAllNodes(card("Fresh upload")).fetchSemanticsNodes().isEmpty())
        onNode(card("Video 24")).assertIsDisplayed()
    }

    @Test fun aReaderAtTheNewestCardBelowItsDaysHeaderFollowsNewerItems() = runComposeUiTest {
        showFeed()
        onNode(hasScrollToIndexAction()).performScrollToIndex(1)
        waitForIdle()
        addFresh()
        waitUntil(timeoutMillis = 15_000) { onAllNodes(card("Fresh upload")).fetchSemanticsNodes().isNotEmpty() }
        onNode(card("Fresh upload")).assertIsDisplayed()
    }

    @Test fun aReaderAtTheSecondOfRowsOfOneCardStaysWhereTheyAre() = runComposeUiTest(320, 700) {
        runBlocking { lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity()) }
        showFeed()
        onNode(hasScrollToIndexAction()).performScrollToIndex(1)
        waitForIdle()
        addFresh()
        threads.run { delay(1_000) }
        waitForIdle()
        assertTrue(onAllNodes(card("Fresh upload")).fetchSemanticsNodes().isEmpty())
        onNode(card("Video 1,")).assertIsDisplayed()
    }

    @Test fun anImportGoesToTheNewestItems() = runComposeUiTest {
        showFeed()
        onNode(hasScrollToIndexAction()).performScrollToIndex(25)
        waitForIdle()
        runBlocking { lib.subscriptions.importAll(listOf(Subscription("rss", "c2", "Beta"))) }
        onNode(card("Video 0")).assertIsDisplayed()
    }

    @Test fun searchFiltersTheFeedAndHandsAMissToTheSources() = runComposeUiTest {
        val sent = mutableListOf<String>()
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}, onSearchSources = { sent += it }) } }
        val field = hasSetTextAction()
        onNodeWithTag("bar-search").performClick()
        onAllNodes(field).onLast().performTextInput("video 7")
        waitUntil(timeoutMillis = 10_000) { onAllNodes(card("Video 0")).fetchSemanticsNodes().isEmpty() }
        onNode(card("Video 7")).assertExists()
        onAllNodes(field).onLast().performTextReplacement("video 7x")
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Search your sources")).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(hasText("Search your sources")).onLast().performClick()
        assertEquals(listOf("video 7x"), sent)
    }
}
