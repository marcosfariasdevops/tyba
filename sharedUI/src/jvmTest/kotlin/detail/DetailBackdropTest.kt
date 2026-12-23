package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import java.awt.image.BufferedImage
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md, "Detail pages": the top of a page takes its cover's colour, and a masked page's does not tell it. */
@OptIn(ExperimentalTestApi::class)
class DetailBackdropTest : UiTest() {
    private fun greenCover(): String {
        val image = BufferedImage(40, 60, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until 40) for (y in 0 until 60) image.setRGB(x, y, 0x11998E)
        val file = Files.createTempFile("cover", ".png").toFile().apply { deleteOnExit() }
        ImageIO.write(image, "png", file)
        return "file://" + file.absolutePath
    }

    private fun ComposeUiTest.show(rating: ContentRating, gate: ContentGate = ContentGate()) {
        val graph = testGraph()
        val cover = greenCover()
        setContent {
            TestHost(graph) {
                val model = remember { richDetail(testLinkEvents(graph), rating = rating, cover = cover) }
                TybaTheme(colors = TybaDark) {
                    CompositionLocalProvider(LocalContentGate provides gate) { Surface { DetailPage(model, "t", {}, {}, contents = rows()) } }
                }
            }
        }
    }

    // why: the corner has nothing over the backdrop, on a page whose bar draws nothing
    private fun ComposeUiTest.corner(): Color = onRoot().captureToImage().toPixelMap()[2, 2]

    @Test fun thePagesTopTakesTheCoversColour() = runComposeUiTest(420, 1000) {
        show(ContentRating.SAFE)
        waitUntil(timeoutMillis = 10_000) { corner().let { it.green > it.red + 0.2f } }
    }

    @Test fun aMaskedPageKeepsTheSurface() = runComposeUiTest(420, 1000) {
        show(ContentRating.EROTICA, ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR))
        repeat(10) {
            Thread.sleep(50)
            waitForIdle()
            assertEquals(TybaDark.surface, corner())
        }
    }
}
