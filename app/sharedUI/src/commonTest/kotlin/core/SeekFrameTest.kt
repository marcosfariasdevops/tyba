package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeekPreview
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SeekFrameTest : UiTest() {
    private val asked = mutableListOf<Long>()
    private val preview = SeekPreview(
        FrameGrabber { ms ->
            asked += ms
            ImageBitmap(32, 18)
        },
    )

    private fun bar(compact: Boolean = false) = @androidx.compose.runtime.Composable {
        LaunchedEffect(preview) { preview.run() }
        SeekBar(0, 100_000, 50_000, emptyList(), emptyList(), {}, Modifier.width(400.dp), compact = compact, preview = preview)
    }

    @Test fun hoveringABufferedTimeShowsItsFrameAboveTheLabel() = runComposeUiTest {
        setContent { TestHost(testGraph()) { bar()() } }
        onNodeWithContentDescription("Seek bar").performMouseInput { moveTo(Offset(40f, 10f)) }
        // why: the frame is grabbed by the preview's own coroutine after the hover
        waitUntil { runCatching { onNodeWithTag("seek-frame").assertExists() }.isSuccess }
        onNodeWithText("0:10").assertExists()
        assertEquals(listOf(10_000L), asked)
    }

    @Test fun anUnbufferedTimeShowsTheLabelOnly() = runComposeUiTest {
        setContent { TestHost(testGraph()) { bar()() } }
        onNodeWithContentDescription("Seek bar").performMouseInput { moveTo(Offset(320f, 10f)) }
        waitForIdle()
        onNodeWithTag("seek-frame").assertDoesNotExist()
        onNodeWithText("1:20").assertExists()
        assertEquals(emptyList(), asked)
    }

    @Test fun theFrameKeepsItsAspectWithinTheBox() {
        assertEquals(DpSize(160.dp, 90.dp), frameSize(256, 144))
        assertEquals(DpSize(67.5.dp, 120.dp), frameSize(144, 256))
    }
}
