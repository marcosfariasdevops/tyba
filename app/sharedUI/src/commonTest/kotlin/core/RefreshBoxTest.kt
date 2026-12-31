@file:OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.test.Test
import kotlin.test.assertEquals
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

@OptIn(ExperimentalTestApi::class)
class RefreshBoxTest : UiTest() {
    private val list: @androidx.compose.runtime.Composable () -> Unit = {
        LazyColumn(Modifier.testTag("list")) { items(30) { Text("row $it") } }
    }

    @Test fun pullingDownRunsTheScreensRefresh() = runComposeUiTest {
        var refreshed = 0
        setContent { TestHost(testGraph()) { RefreshBox(false, { refreshed++ }) { list() } } }
        onNodeWithTag("list").performTouchInput { swipeDown() }
        waitForIdle()
        assertEquals(1, refreshed)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.wheel() {
        repeat(3) {
            onNodeWithTag("list").performMouseInput { scroll(-600f) }
            waitForIdle()
        }
        onNodeWithTag("list").performMouseInput { scroll(600f) }
        waitForIdle()
        onNodeWithTag("list").performMouseInput { scroll(-600f) }
        waitForIdle()
    }

    @Test fun theMouseWheelNeverRefreshes() = runComposeUiTest {
        var refreshed = 0
        setContent { TestHost(testGraph()) { RefreshBox(false, { refreshed++ }) { list() } } }
        wheel()
        assertEquals(0, refreshed)
    }

    @Test fun aTouchPullAfterTheWheelStillRefreshes() = runComposeUiTest {
        var refreshed = 0
        setContent { TestHost(testGraph()) { RefreshBox(false, { refreshed++ }) { list() } } }
        wheel()
        onNodeWithTag("list").performTouchInput { swipeDown() }
        waitForIdle()
        assertEquals(1, refreshed)
    }

    @Test fun aDisabledBoxIgnoresThePull() = runComposeUiTest {
        var refreshed = 0
        setContent { TestHost(testGraph()) { RefreshBox(false, { refreshed++ }, enabled = false) { list() } } }
        onNodeWithTag("list").performTouchInput { swipeDown() }
        waitForIdle()
        assertEquals(0, refreshed)
    }

    @Test fun pullingDownOnARoundScreenStartsARefreshRound() = runComposeUiTest {
        // why: `updates` is a conflating StateFlow, so a short running=true can be missed; a round reads the clock, and a counter cannot be conflated
        val clockReads = AtomicInt(0)
        val graph: TestGraph = testFixture(testDatabase()) { d, _ ->
            coreTestGraph(db = d, clock = {
                val _ = clockReads.incrementAndFetch()
                System.currentTimeMillis()
            })
        }.graph
        // why: a screen on a ViewModel takes its running flag from the feed's updates and starts the round with refreshLater, as SubscriptionsViewModel does
        setContent {
            TestHost(graph) {
                val updates by graph.feed.updates.collectAsState()
                RefreshBox(updates.running, { graph.feed.refreshLater() }) { list() }
            }
        }
        waitForIdle()
        val before = clockReads.load()
        onNodeWithTag("list").performTouchInput { swipeDown() }
        waitUntil(timeoutMillis = 10_000) { clockReads.load() > before }
        waitUntil(timeoutMillis = 10_000) { !graph.feed.updates.value.running }
    }
}
