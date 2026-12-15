package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionIntensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Accessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaHighContrast
import io.gitlab.marcosfariasdev.tyba.sharedui.core.corrected
import io.gitlab.marcosfariasdev.tyba.sharedui.core.correctionMatrix
import io.gitlab.marcosfariasdev.tyba.sharedui.core.simulationMatrix
import io.gitlab.marcosfariasdev.tyba.sharedui.player.segmentColor
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ColorCorrectionTest {
    private val types = CorrectionType.entries.filter { it != CorrectionType.OFF }

    private fun linear(v: Float): Double = if (v <= 0.04045f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)

    private fun simulated(c: Color, type: CorrectionType): DoubleArray {
        val s = simulationMatrix(type, CorrectionIntensity.STRONG)
        val rgb = doubleArrayOf(linear(c.red), linear(c.green), linear(c.blue))
        return DoubleArray(3) { r -> (0..2).sumOf { s[r * 3 + it] * rgb[it] } }
    }

    private fun distance(a: DoubleArray, b: DoubleArray) = sqrt((0..2).sumOf { (a[it] - b[it]).pow(2) })

    @Test fun offIsIdentity() {
        for (i in CorrectionIntensity.entries) {
            assertContentEquals(floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f), correctionMatrix(CorrectionType.OFF, i))
        }
        val c = Color(0xFF3E2FA0)
        assertEquals(c, c.corrected(correctionMatrix(CorrectionType.OFF, CorrectionIntensity.STRONG)))
    }

    @Test fun whiteAndBlackSurvive() {
        for (t in types) {
            for (i in CorrectionIntensity.entries) {
                val m = correctionMatrix(t, i)
                for (c in listOf(Color.White, Color.Black)) {
                    val out = c.corrected(m)
                    assertTrue(abs(out.red - c.red) < 0.02f && abs(out.green - c.green) < 0.02f && abs(out.blue - c.blue) < 0.02f, "$t $i $c -> $out")
                }
            }
        }
    }

    @Test fun matricesAreFinite() {
        for (t in CorrectionType.entries) {
            for (i in CorrectionIntensity.entries) {
                val m = correctionMatrix(t, i)
                assertEquals(9, m.size)
                assertTrue(m.all { it.isFinite() }, "$t $i")
            }
        }
    }

    @Test fun alphaIsKept() {
        val c = Color(0.2f, 0.6f, 0.3f, 0.5f)
        assertEquals(c.alpha, c.corrected(correctionMatrix(CorrectionType.DEUTERANOPIA, CorrectionIntensity.MEDIUM)).alpha, 0.01f)
    }

    @Test fun confusedSegmentColorsMoveApart() {
        val confused = mapOf(
            CorrectionType.PROTANOPIA to (SegmentCategory.SPONSOR to SegmentCategory.SELFPROMO),
            CorrectionType.DEUTERANOPIA to (SegmentCategory.SPONSOR to SegmentCategory.SELFPROMO),
            CorrectionType.TRITANOPIA to (SegmentCategory.SPONSOR to SegmentCategory.INTRO),
        )
        for ((t, pair) in confused) {
            val m = correctionMatrix(t, CorrectionIntensity.MEDIUM)
            val a = segmentColor(pair.first)
            val b = segmentColor(pair.second)
            val before = distance(simulated(a, t), simulated(b, t))
            val after = distance(simulated(a.corrected(m), t), simulated(b.corrected(m), t))
            assertTrue(after > before, "$t $pair before $before after $after")
        }
    }

    @Test fun correctionChangesTheScheme() = runComposeUiTest {
        var corrected: Color? = null
        var contrast: Color? = null
        setContent {
            TestHost(testGraph(), Accessibility(correction = CorrectionType.DEUTERANOPIA)) { corrected = MaterialTheme.colorScheme.primary }
            TestHost(testGraph(), Accessibility(highContrast = true, correction = CorrectionType.DEUTERANOPIA)) { contrast = MaterialTheme.colorScheme.primary }
        }
        waitForIdle()
        assertNotEquals(TybaDark.primary, corrected)
        assertEquals(TybaHighContrast.primary, contrast)
    }
}
