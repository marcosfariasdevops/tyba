package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.channels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/player.md: the About of the video page and of the audio page, drawn from the shared detail contract (docs/ui.md, "Detail pages"). */
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class PlayerAboutTest : UiTest() {
    private val stack = NavState()

    private fun ComposeUiTest.video(n: NowPlaying, gate: ContentGate = ContentGate()) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(stack = stack)) { CompositionLocalProvider(LocalContentGate provides gate) { OpenVideoDetails(graph, n) } } }
        waitForIdle()
    }

    private fun ComposeUiTest.music(n: NowPlaying = richPlaying(type = ContentType.MUSIC), gate: ContentGate = ContentGate()) {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph, shell = testShell(stack = stack)) { player ->
                CompositionLocalProvider(LocalContentGate provides gate) { PlayerActionsTestHost(graph) { AudioPlayer(player, n, EngineState(), emptyQueue(), AudioPlayerEvents({})) } }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.count(text: String) = onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun theDetailsStateEveryFactTheSourceGave() = runComposeUiTest(800, 1600) {
        video(richPlaying())
        onNodeWithTag("detail-synopsis").assertExists()
        onNodeWithText(EPISODE_TEXT).assertExists()
        listOf("Part of", "Creator", "Narrated by", "Category", "Published", "Duration", "Views", "Likes", "Source").forEach { assertEquals(1, count(it), it) }
        assertEquals(1, count("22:05"), "the length")
        assertEquals(1, count("Fixture Tube"), "the source by its name")
    }

    @Test fun aLiveStreamStatesNoLength() = runComposeUiTest(800, 1600) {
        video(richPlaying(live = true))
        assertEquals(0, count("Duration"))
        assertEquals(1, count("Views"))
    }

    @Test fun whatTheSourceDidNotGiveIsNotStated() = runComposeUiTest(800, 1600) {
        video(sparsePlaying())
        onNodeWithTag("detail-synopsis").assertDoesNotExist()
        listOf("Part of", "Creator", "Narrated by", "Category", "Published", "Duration", "Views", "Likes", "Open in browser").forEach { assertEquals(0, count(it), it) }
    }

    @Test fun theWorkAndTheCreatorOpenTheirPages() = runComposeUiTest(800, 1600) {
        video(richPlaying())
        onNode(hasText("Lantern Street", substring = true) and hasClickAction() and hasAnyAncestor(hasTestTag("detail-about"))).performScrollTo().performClick()
        waitForIdle()
        assertEquals("s1", stack.shown.filterIsInstance<SeriesRoute>().single().seriesId)
        onNode(hasText("Ada Inkwell") and hasClickAction() and hasAnyAncestor(hasTestTag("detail-about"))).performScrollTo().performClick()
        waitForIdle()
        assertEquals("UC1", stack.channels.single().creatorId)
    }

    @Test fun aBlurredItemHasNoDetailsToOpen() = runComposeUiTest(800, 1600) {
        val n = richPlaying()
        video(n.copy(item = n.item.copy(contentRating = ContentRating.EROTICA)), ContentGate(sfwMode = true, style = SfwStyle.BLUR))
        onNodeWithTag("details-expand").assertDoesNotExist()
        onNodeWithTag("details-description").assertDoesNotExist()
        onNodeWithText(EPISODE_TEXT).assertDoesNotExist()
    }

    @Test fun theAudioPageHasAnAboutTabInItsPanel() = runComposeUiTest(1280, 900) {
        music()
        onNodeWithTag("detail-about").assertDoesNotExist()
        onNodeWithTag("audio-tab-about").performClick()
        waitForIdle()
        onNodeWithText(EPISODE_TEXT).assertExists()
        listOf("Creator", "Views").forEach { assertEquals(1, count(it), it) }
        onNodeWithTag("details-narrators").assertExists()
    }

    @Test fun aBlurredItemStatesNothingInTheAudioPagesAbout() = runComposeUiTest(1280, 900) {
        val n = richPlaying(type = ContentType.PODCAST)
        music(n.copy(item = n.item.copy(contentRating = ContentRating.EROTICA)), ContentGate(sfwMode = true, style = SfwStyle.BLUR))
        onNodeWithTag("audio-tab-about").performClick()
        waitForIdle()
        onNodeWithText(EPISODE_TEXT).assertDoesNotExist()
    }
}
