package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.luminance
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The colour of a source's tile (docs/ui.md) where it has no icon to take one from. */
// why: the drawn icons need Robolectric's native graphics on the Android host, which UiTest brings
class SourceColourTest : UiTest() {
    @Test fun aSourceWithoutAnIconKeepsItsOwnColour() {
        assertEquals(sourceColour(null, "one"), sourceColour(null, "one"))
        assertNotEquals(sourceColour(null, "one"), sourceColour(null, "two"))
    }

    @Test fun anIconThatDoesNotDecodeFallsBackToTheSourcesColour() = assertEquals(sourceColour(null, "one"), sourceColour(byteArrayOf(1, 2, 3), "one"))

    @Test fun whiteTextReadsOnEveryColour() {
        for (key in 0..400) assertTrue(1.05f / (sourceColour(null, "source$key").luminance() + 0.05f) >= 4.5f, "source$key")
    }

    private fun icon(vararg bands: Pair<Color, Float>): ImageBitmap {
        val image = ImageBitmap(100, 100)
        val canvas = Canvas(image)
        var left = 0f
        for ((colour, width) in bands) {
            canvas.drawRect(left, 0f, left + width, 100f, Paint().apply { color = colour })
            left += width
        }
        return image
    }

    @Test fun theStrongestHueOfTheIconWins() {
        val colour = checkNotNull(dominantColour(icon(Color.Red to 70f, Color.Blue to 30f)))
        assertTrue(colour.red > 0.9f && colour.blue < 0.1f, "$colour")
    }

    @Test fun greyAndSeeThroughPixelsAreSkipped() {
        val colour = checkNotNull(dominantColour(icon(Color.Gray to 60f, Color.Red.copy(alpha = 0.2f) to 20f, Color.Green to 20f)))
        assertTrue(colour.green > 0.9f && colour.red < 0.1f, "$colour")
    }

    @Test fun aGreyIconGivesNoColour() = assertNull(dominantColour(icon(Color.Gray to 50f, Color.White to 50f)))

    @Test fun theColourIsOpaque() = assertEquals(Color.Black.alpha, sourceColour(null, "one").alpha)
}
