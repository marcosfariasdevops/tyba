package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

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
        val library: Library = testLibrary()
        val seen = mutableListOf<Boolean>()
        val job = library.scope.launch { library.updates.collect { seen += it.running } }
        setContent { TestHost(library) { RoundRefreshBox(library) { list() } } }
        onNodeWithTag("list").performTouchInput { swipeDown() }
        waitForIdle()
        runBlocking { library.updates.first { !it.running } }
        job.cancel()
        assertTrue(true in seen)
    }
}
