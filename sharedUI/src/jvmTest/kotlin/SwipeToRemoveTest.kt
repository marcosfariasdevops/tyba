package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.player.SwipeToRemove
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SwipeToRemoveTest {
    @Test fun aRowAtRestShowsNoRemoveBackground() = runComposeUiTest {
        var red = 0
        setContent {
            MaterialTheme {
                red = MaterialTheme.colorScheme.errorContainer.toArgb()
                Box(Modifier.testTag("row")) {
                    SwipeToRemove({}) { Box(Modifier.size(200.dp, 60.dp)) }
                }
            }
        }
        val image = onNodeWithTag("row").captureToImage().toAwtImage() as java.awt.image.BufferedImage
        val pixels = (0 until image.width step 10).flatMap { x -> (0 until image.height step 10).map { y -> image.getRGB(x, y) } }
        assertTrue(pixels.none { it == red }, "the remove background shows under a row that is not being swiped")
    }
}
