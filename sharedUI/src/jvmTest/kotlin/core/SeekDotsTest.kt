package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

@OptIn(ExperimentalTestApi::class)
class SeekDotsTest : UiTest() {
    private fun comment(id: String, text: String) = Comment(id, text, CreatorRef("UC$id", "@$id"))

    @Test fun aMomentIsADotAboveTheTrackWithoutAnyPointer() = runComposeUiTest {
        setContent { TestHost(testGraph()) { SeekBar(0, 100_000, 0, emptyList(), emptyList(), {}, Modifier.width(400.dp), comments = listOf(comment("a", "0:50"))) } }
        waitForIdle()
        val image = onNodeWithContentDescription("Seek bar").captureToImage()
        val pixels = image.toPixelMap()
        // why: the bar is 32 dp tall, so the dot 12 dp above its middle sits an eighth of the way down
        val y = image.height / 8
        assertNotEquals(pixels[image.width / 4, y], pixels[image.width / 2, y])
        assertEquals(pixels[image.width / 4, y], pixels[image.width * 3 / 4, y])
    }

    @Test fun momentsCloserThanADotsWidthShareOneDot() = runComposeUiTest {
        // why: an 80 dp bar has room for 10 dots, so each stands for 10 s of this video
        val comments = listOf(comment("a", "0:50"), comment("b", "0:55"))
        setContent { TestHost(testGraph()) { SeekBar(0, 100_000, 0, emptyList(), emptyList(), {}, Modifier.width(80.dp), comments = comments) } }
        onNodeWithContentDescription("Seek bar").performMouseInput { moveTo(center) }
        waitForIdle()
        onNodeWithText("0:50 · 2 comments").assertExists()
    }
}
