package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionIntensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Accessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OsCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.colorCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.corrected
import io.gitlab.marcosfariasdev.tyba.sharedui.core.correctionMatrix
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.wholeAppActive
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WholeAppCorrectionTest {
    private val source = Color(0xFFD25A28)
    private val matrix = correctionMatrix(CorrectionType.DEUTERANOPIA, CorrectionIntensity.STRONG)

    private fun render(m: FloatArray?): Color {
        var pixel = Color.Unspecified
        runComposeUiTest {
            setContent { Box(Modifier.testTag("box").size(8.dp).colorCorrection(m).background(source)) }
            waitForIdle()
            val map = onNodeWithTag("box").captureToImage().toPixelMap()
            pixel = map[map.width / 2, map.height / 2]
        }
        return pixel
    }

    private fun assertClose(expected: Color, actual: Color) {
        for ((e, a) in listOf(expected.red to actual.red, expected.green to actual.green, expected.blue to actual.blue)) {
            assertTrue(abs(e - a) * 255 <= 3f, "expected $expected got $actual")
        }
    }

    @Test fun filterMatchesPerColorCorrection() {
        val got = render(matrix)
        val shift = abs(source.corrected(matrix).green - source.green) * 255
        assertTrue(shift > 10f, "the test color must move under the matrix, moved $shift")
        assertClose(source.corrected(matrix), got)
    }

    @Test fun nullMatrixLeavesPixelUnchanged() = assertClose(source, render(null))

    private fun renderMedia(wholeApp: Boolean): Color {
        var pixel = Color.Unspecified
        runComposeUiTest {
            setContent {
                TestHost(testGraph(), Accessibility(correction = CorrectionType.DEUTERANOPIA, correctionIntensity = CorrectionIntensity.STRONG, wholeApp = wholeApp)) {
                    Box(Modifier.testTag("box").size(8.dp).mediaCorrection().background(source))
                }
            }
            waitForIdle()
            val map = onNodeWithTag("box").captureToImage().toPixelMap()
            pixel = map[map.width / 2, map.height / 2]
        }
        return pixel
    }

    @Test fun wholeAppCorrectsRolesToo() = runComposeUiTest {
        var primary: Color? = null
        setContent {
            TestHost(testGraph(), Accessibility(correction = CorrectionType.DEUTERANOPIA, wholeApp = true)) { primary = MaterialTheme.colorScheme.primary }
        }
        waitForIdle()
        assertTrue(primary != TybaDark.primary)
    }

    @Test fun mediaMatrixOnlyInWholeApp() {
        assertNull(Accessibility(correction = CorrectionType.DEUTERANOPIA).mediaMatrix)
        assertTrue(Accessibility(correction = CorrectionType.DEUTERANOPIA, wholeApp = true).mediaMatrix != null)
        assertNull(Accessibility(correction = CorrectionType.DEUTERANOPIA, wholeApp = true, highContrast = true).mediaMatrix)
        assertNull(Accessibility(wholeApp = true).mediaMatrix)
    }

    @Test fun mediaCorrectionFiltersOnlyInWholeApp() {
        assertClose(source.corrected(matrix), renderMedia(true))
        assertClose(source, renderMedia(false))
    }

    @Test fun wholeAppActiveTable() {
        val known = { on: Boolean, kde: Boolean -> OsCorrection.Known(on, null, kde) }
        assertEquals(false, wholeAppActive(CorrectionScope.APP_COLORS, OsCorrection.None))
        assertEquals(true, wholeAppActive(CorrectionScope.WHOLE_APP, OsCorrection.None))
        assertEquals(true, wholeAppActive(CorrectionScope.WHOLE_APP, OsCorrection.Unknown))
        assertEquals(false, wholeAppActive(CorrectionScope.WHOLE_APP, null))
        assertEquals(false, wholeAppActive(CorrectionScope.WHOLE_APP, known(true, true)))
        assertEquals(true, wholeAppActive(CorrectionScope.WHOLE_APP, known(false, true)))
        assertEquals(false, wholeAppActive(CorrectionScope.WHOLE_APP, known(false, false)))
        assertEquals(false, wholeAppActive(CorrectionScope.APP_COLORS, known(false, true)))
    }
}
