package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaHighContrast
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaLight
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastRatio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/ui.md, "Detail pages": the colour a page takes from its cover, and how much of it the text over it allows. */
class CoverColourTest {
    private fun cover(vararg parts: Pair<Color, Int>) = parts.flatMap { (colour, count) -> List(count) { colour.toArgb() } }.toIntArray()

    @Test fun aCoverOfOneColourGivesIt() {
        assertEquals(Color(0xFF11998E), coverColour(cover(Color(0xFF11998E) to 64)))
    }

    @Test fun aColourTellsMoreOfACoverThanItsGreys() {
        assertEquals(Color(0xFFDD2476), coverColour(cover(Color(0xFF202020) to 40, Color(0xFFF0F0F0) to 40, Color(0xFFDD2476) to 20)))
    }

    @Test fun aCoverInGreysGivesTheGreyThereIsMostOf() {
        assertEquals(Color(0xFF404040), coverColour(cover(Color(0xFF404040) to 50, Color(0xFFE0E0E0) to 10)))
    }

    @Test fun aCoverWithNothingOpaqueGivesNoColour() {
        assertNull(coverColour(cover(Color.Transparent to 9)))
        assertNull(coverColour(IntArray(0)))
    }

    private val covers = (0 until 360 step 15).flatMap { hue -> listOf(0.3f, 0.7f, 1f).flatMap { s -> listOf(0.1f, 0.5f, 0.9f).map { l -> Color.hsl(hue.toFloat(), s, l) } } } + listOf(Color.Black, Color.Gray, Color.White)

    @Test fun textOverAnyCoversBackdropStaysReadable() {
        listOf(Triple("dark", TybaDark, 4.5), Triple("light", TybaLight, 4.5), Triple("high contrast", TybaHighContrast, 7.0)).forEach { (name, scheme, ratio) ->
            val texts = listOf(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary, scheme.error)
            covers.forEach { cover ->
                val strength = backdropStrength(cover, scheme.surface, texts, ratio)
                assertTrue(strength in 0f..0.55f, "$name $cover $strength")
                // why: the backdrop fades out, so a text can lie over any strength up to the full one
                (0..20).forEach { step ->
                    val under = cover.copy(alpha = strength * step / 20).compositeOver(scheme.surface)
                    texts.forEach { text -> assertTrue(contrastRatio(text, under) >= ratio - 0.05, "$name: $text on $cover at $step/20 is ${contrastRatio(text, under)}") }
                }
            }
        }
    }

    @Test fun aColourTheTextAllowsIsAsStrongAsABackdropGets() {
        assertEquals(0.55f, backdropStrength(Color(0xFF0F2027), TybaDark.surface, listOf(TybaDark.onSurface), 4.5), 0.001f)
    }

    @Test fun textThatIsFaintOnTheBareSurfaceIsMadeNoFainter() {
        val faint = Color(0xFF555555)
        val bare = contrastRatio(faint, Color.Black)
        assertTrue(bare < 4.5)
        assertEquals(0f, backdropStrength(Color.White, Color.Black, listOf(faint), 4.5))
        assertEquals(0.55f, backdropStrength(Color.Black, Color.Black, listOf(faint), 4.5), 0.001f)
    }
}
