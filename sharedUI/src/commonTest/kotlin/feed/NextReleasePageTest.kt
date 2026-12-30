package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.series.testSeriesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testChannelViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** The next release on the page of a followed work or channel, with the way to Upcoming (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class NextReleasePageTest : UiTest() {
    private val graph = testGraph()
    private val seed = UpcomingSeed(graph, System.currentTimeMillis())

    private fun ComposeUiTest.nextRelease() {
        waitUntilAtLeastOneExists(hasTestTag("next-release-open"))
        onNodeWithTag("next-release").performScrollTo()
        onNodeWithText("See in Upcoming").assertExists()
    }

    @Test fun aFollowedSeriesSaysWhenItsNextEntryIsExpected() = runComposeUiTest(411, 1600) {
        runBlocking { seed.monthly() }
        val route = SeriesRoute(UPCOMING_SOURCE, "monthly", "Lantern Street")
        setContent { TestHost(graph, shell = testShell()) { SeriesScreen(route, {}, onBack = {}, viewModel = remember { testSeriesViewModel(graph, route) }) } }
        nextRelease()
        onNodeWithText("Chapter 5 expected", substring = true).assertExists()
    }

    @Test fun aFollowedChannelSaysWhenItsNextUploadIsExpected() = runComposeUiTest(411, 1600) {
        runBlocking { seed.weekly() }
        val route = ChannelRoute(UPCOMING_SOURCE, "weekly", "Slow Code")
        setContent { TestHost(graph, shell = testShell()) { ChannelScreen(route, {}, onView = {}, onBack = {}, onOpenPlaylist = {}, viewModel = remember { testChannelViewModel(graph, route) }) } }
        nextRelease()
        onNodeWithText("Next release expected", substring = true).assertExists()
    }
}
