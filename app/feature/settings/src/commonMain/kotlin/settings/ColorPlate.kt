package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_deutan
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_protan
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_cc_tritan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.corrected
import org.jetbrains.compose.resources.stringResource
import kotlin.math.sqrt
import kotlin.random.Random

data class PlateDot(val x: Float, val y: Float, val r: Float, val figure: Boolean, val shade: Int)

private const val SHADES = 3
private const val GAP = 0.004f
private val RADII = floatArrayOf(0.04f, 0.03f, 0.024f, 0.019f, 0.015f, 0.012f, 0.009f)
private const val ATTEMPTS = 4000

// why: 5x7 bitmaps, one string per row, only the digits a plate shows
private val Font = mapOf(
    7 to listOf("#####", "....#", "...#.", "..#..", "..#..", "..#..", "..#.."),
    3 to listOf("####.", "....#", "....#", ".###.", "....#", "....#", "####."),
    5 to listOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
)

private const val GLYPH_W = 0.5f
private const val GLYPH_H = 0.7f

fun plateDigit(type: CorrectionType): Int = when (type) {
    CorrectionType.PROTANOPIA -> 7
    CorrectionType.DEUTERANOPIA -> 3
    CorrectionType.TRITANOPIA -> 5
    CorrectionType.OFF -> 0
}

// why: x and y are in the plate's unit square, so the glyph is a box centred in it
fun glyphHit(digit: Int, x: Float, y: Float): Boolean {
    val rows = Font[digit] ?: return false
    val u = (x - (1f - GLYPH_W) / 2f) / GLYPH_W
    val v = (y - (1f - GLYPH_H) / 2f) / GLYPH_H
    if (u < 0f || u >= 1f || v < 0f || v >= 1f) return false
    return rows[(v * 7).toInt()][(u * 5).toInt()] == '#'
}

fun plateDots(type: CorrectionType): List<PlateDot> {
    val digit = plateDigit(type)
    val random = Random(1000 + digit)
    val dots = ArrayList<PlateDot>()
    for (r in RADII) {
        repeat(ATTEMPTS) {
            val x = random.nextFloat()
            val y = random.nextFloat()
            val dx = x - 0.5f
            val dy = y - 0.5f
            val shade = random.nextInt(SHADES)
            if (sqrt(dx * dx + dy * dy) + r > 0.5f) return@repeat
            if (dots.any {
                    val ex = it.x - x
                    val ey = it.y - y
                    sqrt(ex * ex + ey * ey) < it.r + r + GAP
                }
            ) {
                return@repeat
            }
            dots += PlateDot(x, y, r, glyphHit(digit, x, y), shade)
        }
    }
    return dots
}

private fun rgb(r: Int, g: Int, b: Int) = Color(r, g, b)

// why: figure and ground pairs lie on the type's confusion line, so under the strong simulation matrix the shades of each list land on the same colors
fun plateFigure(type: CorrectionType): List<Color> = when (type) {
    CorrectionType.PROTANOPIA, CorrectionType.DEUTERANOPIA -> listOf(rgb(225, 95, 50), rgb(235, 125, 60), rgb(240, 110, 70))
    CorrectionType.TRITANOPIA -> listOf(rgb(40, 90, 200), rgb(60, 110, 215), rgb(80, 125, 220))
    CorrectionType.OFF -> emptyList()
}

fun plateGround(type: CorrectionType): List<Color> = when (type) {
    CorrectionType.PROTANOPIA -> listOf(rgb(90, 126, 51), rgb(105, 150, 60), rgb(45, 144, 72))
    CorrectionType.DEUTERANOPIA -> listOf(rgb(33, 174, 24), rgb(36, 195, 39), rgb(75, 186, 54))
    CorrectionType.TRITANOPIA -> listOf(rgb(60, 123, 132), rgb(69, 141, 150), rgb(75, 150, 159))
    CorrectionType.OFF -> emptyList()
}

@Composable
fun correctionLabel(type: CorrectionType): String = stringResource(
    when (type) {
        CorrectionType.OFF -> SettingsRes.string.a11y_cc_off
        CorrectionType.PROTANOPIA -> SettingsRes.string.a11y_cc_protan
        CorrectionType.DEUTERANOPIA -> SettingsRes.string.a11y_cc_deutan
        CorrectionType.TRITANOPIA -> SettingsRes.string.a11y_cc_tritan
    },
)

@Composable
fun ColorPlate(type: CorrectionType, matrix: FloatArray?, modifier: Modifier = Modifier) {
    val dots = remember(type) { plateDots(type) }
    val colors = remember(type, matrix?.toList()) {
        fun shade(list: List<Color>) = list.map { if (matrix == null) it else it.corrected(matrix) }
        shade(plateFigure(type)) to shade(plateGround(type))
    }
    val name = correctionLabel(type)
    Canvas(modifier.aspectRatio(1f).semantics { contentDescription = name }) {
        val side = size.minDimension
        for (d in dots) {
            val list = if (d.figure) colors.first else colors.second
            drawCircle(list[d.shade], d.r * side, Offset(d.x * side, d.y * side))
        }
    }
}
