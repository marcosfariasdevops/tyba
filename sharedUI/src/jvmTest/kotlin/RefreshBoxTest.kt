package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary as coreTestLibrary

@OptIn(ExperimentalTestApi::class)
class RefreshBoxTest {
    private val list: @androidx.compose.runtime.Composable () -> Unit = {
        LazyColumn(Modifier.testTag("list")) { items(30) { Text("row $it") } }
    }

    @Test fun pullingDownRunsTheScreensRefresh() = runComposeUiTest {
        var refreshed = 0
        setContent { TestHost(testLibrary()) { RefreshBox(false, { refreshed++ }) { list() } } }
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
        setContent { TestHost(testLibrary()) { RefreshBox(false, { refreshed++ }) { list() } } }
        wheel()
        assertEquals(0, refreshed)
    }

    @Test fun aTouchPullAfterTheWheelStillRefreshes() = runComposeUiTest {
        var refreshed = 0
        setContent { TestHost(testLibrary()) { RefreshBox(false, { refreshed++ }) { list() } } }
        wheel()
        onNodeWithTag("list").performTouchInput { swipeDown() }
        waitForIdle()
        assertEquals(1, refreshed)
    }

    @Test fun aDisabledBoxIgnoresThePull() = runComposeUiTest {
        var refreshed = 0
        setContent { TestHost(testLibrary()) { RefreshBox(false, { refreshed++ }, enabled = false) { list() } } }
        onNodeWithTag("list").performTouchInput { swipeDown() }
        waitForIdle()
        assertEquals(0, refreshed)
    }

    @Test fun pullingDownOnARoundScreenStartsARefreshRound() = runComposeUiTest {
        // why: `updates` is a conflating StateFlow, so a short running=true can be missed; a round reads the clock, and a counter cannot be conflated
        val clockReads = AtomicInteger()
        val library: Library = testFixture(testDatabase()) { d, _ ->
            coreTestLibrary(db = d, clock = {
                clockReads.incrementAndGet()
                System.currentTimeMillis()
            })
        }.library
        // why: a screen on a ViewModel takes its running flag from the feed's updates and starts the round with refreshLater, as SubscriptionsViewModel does
        setContent {
            TestHost(library) {
                val updates by library.feed.updates.collectAsState()
                RefreshBox(updates.running, { library.feed.refreshLater() }) { list() }
            }
        }
        waitForIdle()
        val before = clockReads.get()
        onNodeWithTag("list").performTouchInput { swipeDown() }
        waitUntil(timeoutMillis = 10_000) { clockReads.get() > before }
        waitUntil(timeoutMillis = 10_000) { !library.feed.updates.value.running }
    }
}
