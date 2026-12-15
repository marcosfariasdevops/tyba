package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class MenusTest : UiTest() {
    @Test
    fun aRightClickCallsBackWithThePointerAndNeverReachesTheNodesOwnClick() = runComposeUiTest {
        val at = mutableListOf<Offset>()
        var clicks = 0
        setContent { Box(Modifier.testTag("box").size(100.dp).onSecondaryClick { at += it }.clickable { clicks++ }) }
        onNodeWithTag("box").performMouseInput { rightClick() }
        assertEquals(1, at.size)
        assertEquals(0, clicks)
        onNodeWithTag("box").performClick()
        assertEquals(1, at.size)
        assertEquals(1, clicks)
    }

    @Test
    fun aRightClickCallsTheUpdatedCallbackNotTheFirstOne() = runComposeUiTest {
        val seen = mutableListOf<Int>()
        var n by mutableIntStateOf(1)
        setContent {
            val captured = n
            Box(Modifier.testTag("box").size(100.dp).onSecondaryClick { seen += captured })
        }
        onNodeWithTag("box").performMouseInput { rightClick() }
        n = 2
        waitForIdle()
        onNodeWithTag("box").performMouseInput { rightClick() }
        assertEquals(listOf(1, 2), seen)
    }

    @Test
    fun theContextMenuBoxOpensItsMenuOnARightClickOnlyAndItsItemsCloseIt() = runComposeUiTest {
        var picked = 0
        var clicks = 0
        setContent {
            TestHost(testGraph()) {
                ContextMenuBox({ close ->
                    DropdownMenuItem({ Text("Pick") }, {
                        close()
                        picked++
                    })
                }) { right ->
                    Box(right.testTag("box").size(100.dp).clickable { clicks++ })
                }
            }
        }
        onNodeWithTag("box").performClick()
        onNodeWithText("Pick").assertDoesNotExist()
        onNodeWithTag("box").performMouseInput { rightClick() }
        assertEquals(1, clicks)
        onNodeWithText("Pick").performClick()
        assertEquals(1, picked)
        onNodeWithText("Pick").assertDoesNotExist()
    }
}
