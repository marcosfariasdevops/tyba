package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.StatsPeriod
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** docs/ui.md, "SFW toggle": the watch statistics name no channel the gate blurs and leave out what it hides. */
@OptIn(ExperimentalTestApi::class)
class WatchStatsSfwTest : UiTest() {
    private fun item(id: String, creator: String, rating: ContentRating) = PlayItem("rss", id, ContentType.VIDEO, "T$id", "u$id", creator, creator, contentRating = rating)

    private fun ComposeUiTest.stats(sfw: Boolean, style: SfwStyle) {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
            graph.prefs.set(SfwModePref, sfw)
            graph.prefs.set(SfwStylePref, style)
            listOf(item("a", "Secret creator", ContentRating.EROTICA) to 40_000L, item("b", "Open creator", ContentRating.SAFE) to 20_000L).forEach { (item, millis) ->
                graph.history.recordProgress(item, 1_000, 100_000, live = false)
                graph.history.recordWatch(item, millis, millis)
            }
        }
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                val stats by remember { graph.history.watchStats(StatsPeriod.ALL) }.collectAsState(null)
                WatchStatsView(stats, StatsPeriod.ALL)
            }
        }
        waitUntilAtLeastOneExists(hasText("Open creator", substring = true), 5_000)
    }

    private fun ComposeUiTest.assertNoSecret() {
        onAllNodesWithText("Secret", substring = true, useUnmergedTree = true).assertCountEquals(0)
        onAllNodesWithContentDescription("Secret", substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun aBlurredChannelIsNotNamed() = runComposeUiTest(1300, 900) {
        stats(sfw = true, style = SfwStyle.BLUR)
        assertNoSecret()
        // why: its share stays, under the label a blurred card has, in the channel list and in the donut's key
        onAllNodes(hasContentDescription(runBlocking { getString(CoreRes.string.sfw_blurred) }), useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun aHiddenChannelHasNoRow() = runComposeUiTest(1300, 900) {
        stats(sfw = true, style = SfwStyle.HIDE)
        assertNoSecret()
        onAllNodes(hasContentDescription(runBlocking { getString(CoreRes.string.sfw_blurred) }), useUnmergedTree = true).assertCountEquals(0)
        onAllNodesWithText("1 · 1").assertCountEquals(1)
    }

    @Test
    fun withSfwModeOffBothChannelsAreNamed() = runComposeUiTest(1300, 900) {
        stats(sfw = false, style = SfwStyle.HIDE)
        waitUntilAtLeastOneExists(hasText("Secret creator", substring = true), 5_000)
        onAllNodesWithText("2 · 2").assertCountEquals(1)
    }
}
