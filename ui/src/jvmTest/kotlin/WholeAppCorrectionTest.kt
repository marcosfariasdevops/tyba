package io.gitlab.marcosfariasdev.tyba.ui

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
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.CorrectionIntensity
import io.gitlab.marcosfariasdev.tyba.core.library.CorrectionScope
import io.gitlab.marcosfariasdev.tyba.core.library.CorrectionType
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
            setContent { Box(Modifier.testTag("box").size(8.dp).wholeAppCorrection(m).background(source)) }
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

    @Test fun wholeAppLeavesRolesUncorrected() = runComposeUiTest {
        var primary: Color? = null
        var applied: Color? = null
        setContent {
            TestHost(testLibrary(), Accessibility(correction = CorrectionType.DEUTERANOPIA, wholeApp = true)) {
                primary = MaterialTheme.colorScheme.primary
                applied = source.appCorrected
            }
        }
        waitForIdle()
        assertEquals(TybaDark.primary, primary)
        assertEquals(source, applied)
    }

    @Test fun windowMatrixOnlyInWholeApp() {
        assertNull(Accessibility(correction = CorrectionType.DEUTERANOPIA).windowMatrix)
        assertTrue(Accessibility(correction = CorrectionType.DEUTERANOPIA, wholeApp = true).windowMatrix != null)
        assertNull(Accessibility(correction = CorrectionType.DEUTERANOPIA, wholeApp = true, highContrast = true).windowMatrix)
        assertNull(Accessibility(wholeApp = true).windowMatrix)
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
