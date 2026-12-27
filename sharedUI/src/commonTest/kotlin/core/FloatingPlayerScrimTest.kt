package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.miniplayer_close
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class FloatingPlayerScrimTest : UiTest() {
    @Test fun scrimAndCloseShowOverThePicture() = runComposeUiTest {
        val graph = testGraph()
        setContent {
            PlayerTestHost(graph) { player ->
                DisposableEffect(Unit) {
                    player.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u"))
                    onDispose {}
                }
                FloatingPlayer(player, MiniPlayerAnchor.BOTTOM_RIGHT, {}, Modifier)
            }
        }
        waitForIdle()
        onNodeWithTag("floating-player-scrim", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithContentDescription(kotlinx.coroutines.runBlocking { getString(CoreRes.string.miniplayer_close) }, useUnmergedTree = true).assertIsDisplayed()
    }
}
