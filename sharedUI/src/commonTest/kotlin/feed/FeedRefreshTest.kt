@file:OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.concurrent.atomics.AtomicLong
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

@OptIn(ExperimentalTestApi::class)
class FeedRefreshTest : UiTest() {
    private val threads = TestThreads()
    private val gate = CompletableDeferred<Unit>()
    private val clock = AtomicLong(1_000_000L)
    private val db = testDatabase()
    private val lib: TestGraph = testFixture(db) { d, _ ->
        val http = HttpClient(
            MockEngine {
                gate.await()
                respond("", HttpStatusCode.NotFound)
            },
        ) { expectSuccess = true }
        coreTestGraph(db = d, http = http, clock = { clock.load() })
    }.graph

    @AfterTest fun closeThreads() = threads.close()

    private val zone = systemTimeZone()

    private fun at(day: LocalDate, hour: Int, minute: Int) = LocalDateTime(day.year, day.month, day.day, hour, minute).toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

    @Test fun aRoundStartedFromTheFeedFinishesAfterTheFeedIsLeft() = runComposeUiTest {
        runBlocking { db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "https://h/bad", "Bad"))) }
        var shown by mutableStateOf(true)
        setContent { TestHost(lib, desktop = true) { if (shown) FeedScreen({}, onOpenSubscriptions = {}) } }
        onNodeWithContentDescription("Refresh").assertDoesNotExist()
        onNodeWithContentDescription("More options").performClick()
        // why: the empty list has a Refresh button of its own
        onNode(hasText("Refresh") and hasAnySibling(hasText("Refresh all"))).performClick()
        waitUntil(timeoutMillis = 15_000) { lib.feed.updates.value.running }
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithContentDescription("Stop").fetchSemanticsNodes().isNotEmpty() }
        shown = false
        waitForIdle()
        gate.complete(Unit)
        waitUntil(timeoutMillis = 15_000) { !lib.feed.updates.value.running }
        assertNotNull(runBlocking { db.subscriptions().list().single().lastRefreshMillis }, "the round stored its result")
    }

    // why: a button that moves between press and release loses the click
    @Test fun aRoundMovesNoOtherButtonOfTheBar() = runComposeUiTest {
        runBlocking { db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "https://h/bad", "Bad"))) }
        setContent { TestHost(lib, desktop = true) { FeedScreen({}, onOpenSubscriptions = {}) } }

        fun places() = listOf("Subscriptions", "More options").map { onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot }
        waitForIdle()
        val atRest = places()
        onNodeWithContentDescription("More options").performClick()
        onNode(hasText("Refresh") and hasAnySibling(hasText("Refresh all"))).performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithContentDescription("Stop").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(atRest, places())
        gate.complete(Unit)
        waitUntil(timeoutMillis = 15_000) { !lib.feed.updates.value.running }
    }

    @Test fun onATouchDeviceTheOverflowLeavesRefreshToThePull() = runComposeUiTest {
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        onNodeWithContentDescription("More options").performClick()
        onNodeWithText("Refresh all").assertExists()
        onNodeWithText("Refresh").assertDoesNotExist()
    }

    @Test fun todayFollowsTheLibraryClockPastMidnight() = runComposeUiTest {
        val day = LocalDate(2026, 3, 10)
        clock.store(at(day, 23, 59))
        runBlocking {
            db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
            db.feed().upsertAll(listOf(FeedItem("rss", "i1", "c1", "Alpha", ContentType.VIDEO, "Late upload", "u1", publishedAtMillis = clock.load(), fetchedAtMillis = clock.load())))
        }
        setContent { TestHost(lib) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithContentDescription("Late upload", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, onAllNodes(hasText("Today")).fetchSemanticsNodes().size)
        clock.store(at(day.plus(1, DateTimeUnit.DAY), 0, 1))
        mainClock.advanceTimeBy(2 * 60_000L)
        waitForIdle()
        assertEquals(1, onAllNodes(hasText("Yesterday")).fetchSemanticsNodes().size)
        assertEquals(0, onAllNodes(hasText("Today")).fetchSemanticsNodes().size)
    }
}
