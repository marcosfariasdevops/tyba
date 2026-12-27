package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_screenshot_failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PlayerSnackbarTest : UiTest() {
    @Test fun theAppsOneSnackbarShowsWhileThePlayerIsExpanded() = runComposeUiTest(1000, 800) {
        val graph = testGraph()
        val ui = testPlayerUi(graph)
        setContent { TestApp(graph, ui, desktop = DesktopUi()) }
        ui.controller.open(PlayItem("s", "i", ContentType.VIDEO, "t", "u"))
        ui.expanded = true
        waitForIdle()
        onRoot().performKeyInput {
            keyDown(Key.CtrlLeft)
            pressKey(Key.S)
            keyUp(Key.CtrlLeft)
        }
        val saved = hasText(runBlocking { getString(PlayerRes.string.player_screenshot_failed) }, substring = true) or hasText("png", substring = true)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(saved).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(ui.expanded)
    }
}
