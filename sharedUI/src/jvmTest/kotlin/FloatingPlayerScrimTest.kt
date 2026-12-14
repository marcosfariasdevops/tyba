package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.miniplayer_close
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class FloatingPlayerScrimTest {
    @Test fun scrimAndCloseShowOverThePicture() = runComposeUiTest {
        val library = testLibrary()
        setContent {
            TestHost(library) {
                val player = LocalPlayerUi.current
                DisposableEffect(Unit) {
                    player.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u"))
                    onDispose {}
                }
                FloatingPlayer(player, MiniPlayerAnchor.BOTTOM_RIGHT, {}, Modifier)
            }
        }
        waitForIdle()
        onNodeWithTag("floating-player-scrim", useUnmergedTree = true).assertIsDisplayed()
        onNodeWithContentDescription(kotlinx.coroutines.runBlocking { getString(Res.string.miniplayer_close) }, useUnmergedTree = true).assertIsDisplayed()
    }
}
