package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuckPref
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FloatingPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertFalse

/** docs/ui.md, "SFW toggle": what stands over the app's tabs or over a page while something plays does not name what the content gate blurs or hides. */
@OptIn(ExperimentalTestApi::class)
class SfwPlayingTest : UiTest() {
    private val secret = PlayItem("s", "m1", ContentType.VIDEO, "Secret title", "u", "c", "Secret creator", contentRating = ContentRating.EROTICA)
    private val graph by lazy { testGraph() }
    private val open = ContentGate(max = ContentRating.PORNOGRAPHIC)

    // why: a name spoken to a screen reader is as much a leak as one on the screen
    private val named = SemanticsMatcher("names the item") { node ->
        val spoken = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        val drawn = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        (spoken + drawn).any { "Secret" in it }
    }

    /** [content] over [secret] playing names it with SFW mode off and not under either style, and pause still works there. */
    private fun masks(audioOnly: Boolean = false, content: @Composable (PlayerUi) -> Unit) = runComposeUiTest(800, 600) {
        val blurred = runBlocking { getString(CoreRes.string.sfw_blurred) }
        lateinit var ui: PlayerUi
        var gate by mutableStateOf(open)
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                CompositionLocalProvider(LocalContentGate provides gate) { content(player) }
            }
        }
        runBlocking { ui.controller.play(secret) }
        if (audioOnly) ui.controller.setAudioOnly(true, remember = false)
        ui.expanded = false
        waitForIdle()
        assertFalse(onAllNodes(named, useUnmergedTree = true).fetchSemanticsNodes().isEmpty(), "nothing names the item with SFW mode off")
        for (style in SfwStyle.entries) {
            gate = open.copy(sfwMode = true, style = style)
            waitForIdle()
            onAllNodes(named, useUnmergedTree = true).assertCountEquals(0)
            onNode(hasContentDescription(blurred, substring = true)).assertExists()
        }
        stillPauses(ui)
        gate = open
        waitForIdle()
        assertFalse(onAllNodes(named, useUnmergedTree = true).fetchSemanticsNodes().isEmpty(), "the name does not come back")
    }

    private fun ComposeUiTest.stillPauses(ui: PlayerUi) {
        val engine = ui.controller.engine as FakeEngine
        engine.begin()
        waitForIdle()
        onNodeWithContentDescription("Pause").performClick()
        waitForIdle()
        assertFalse(engine.state.value.playing, "what plays can no longer be paused")
    }

    @Test fun theMiniPlayerMasksAVideo() = masks { MiniPlayer(it) }

    @Test fun theMiniPlayerMasksASound() = masks(audioOnly = true) { MiniPlayer(it) }

    @Test fun theFloatingPlayerMasksAVideo() = masks { FloatingPlayer(it, MiniPlayerAnchor.BOTTOM_RIGHT, {}) }

    @Test fun theFloatingPlayerMasksASound() = masks(audioOnly = true) { FloatingPlayer(it, MiniPlayerAnchor.BOTTOM_RIGHT, {}) }

    @Test fun theReadersPlayerBarMasksIt() = masks { Box(Modifier.fillMaxSize()) { ReaderPlayer(it, rememberPref(graph.prefs, ReaderPlayerTuckPref), chrome = true) } }

    @Test fun theMiniPlayerCoversThePictureOfWhatItMasks() = runComposeUiTest {
        lateinit var ui: PlayerUi
        var gate by mutableStateOf(open)
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                CompositionLocalProvider(LocalContentGate provides gate) { MiniPlayer(player) }
            }
        }
        runBlocking { ui.controller.play(secret) }
        ui.expanded = false
        waitForIdle()
        onNode(hasTestTag("playing-covered"), useUnmergedTree = true).assertDoesNotExist()
        gate = open.copy(sfwMode = true)
        waitForIdle()
        onNode(hasTestTag("playing-covered"), useUnmergedTree = true).assertExists()
    }
}
