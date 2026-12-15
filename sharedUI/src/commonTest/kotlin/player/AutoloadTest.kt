package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagePuller
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedFooter
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AutoloadTest : UiTest() {
    private fun run(auto: Boolean, busy: Boolean, pullerDispatcher: CoroutineDispatcher = Dispatchers.Unconfined): Pair<Int, ComposeCheck> {
        var calls = 0
        lateinit var check: ComposeCheck
        runComposeUiTest {
            setContent {
                TestHost(testGraph()) {
                    // why: the puller reads autoload before the first update, as PagePullerTest's runCurrent does; the composition's own dispatcher
                    // runs on the next frame on Android, after the footer has composed
                    val scope = rememberCoroutineScope { pullerDispatcher }
                    val list = remember { PagePuller(scope, flowOf(auto), { busy }) { calls++ }.also { it.update(hasMore = true, loading = false, loaded = 0) } }
                    LazyVerticalGrid(GridCells.Fixed(1)) { pagedFooter(list) }
                }
            }
            waitForIdle()
            check = ComposeCheck(
                button = runCatching { onNodeWithText("Load more").assertExists() }.isSuccess,
                paused = runCatching { onNodeWithText("Paused while this source is busy. Load more").assertExists() }.isSuccess,
            )
            if (check.paused) {
                onNodeWithText("Paused while this source is busy. Load more").performClick()
                waitForIdle()
            }
        }
        return calls to check
    }

    data class ComposeCheck(val button: Boolean, val paused: Boolean)

    @Test fun onLoadsByItself() = assertEquals(1 to ComposeCheck(button = false, paused = false), run(auto = true, busy = false))

    @Test fun offShowsTheButton() = assertEquals(0 to ComposeCheck(button = true, paused = false), run(auto = false, busy = false))

    @Test fun aBusySourcePausesAtTheButton() = assertEquals(1 to ComposeCheck(button = false, paused = true), run(auto = true, busy = true))
}
