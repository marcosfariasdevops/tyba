package io.gitlab.marcosfariasdev.tyba.sharedui.tag

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertTrue

/** A first page that fails shows only the error, with no loading skeleton (#1426). */
@OptIn(ExperimentalTestApi::class)
class TagErrorSkeletonTest : UiTest() {
    @Test fun aFirstPageErrorShowsNoSkeleton() = runComposeUiTest(420, 900) {
        val lib = testGraph()
        val route = TagRoute("gone.ext", "t1", "Action")
        val vm = testTagViewModel(lib, route)
        setContent { TestHost(lib, shell = testShell()) { TagScreen(route, {}, onBack = {}, viewModel = vm) } }
        waitUntil(timeoutMillis = 5_000) { vm.uiState.value.error != null && !vm.uiState.value.busy }
        mainClock.advanceTimeBy(300)
        waitForIdle()
        assertTrue(onAllNodesWithTag("skeleton-thumb", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        onNodeWithText("Could not load the series", substring = true).assertExists()
    }
}
