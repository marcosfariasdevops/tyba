package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionIntensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OsCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OsCorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.corrected
import io.gitlab.marcosfariasdev.tyba.sharedui.core.simulationMatrix
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_cc_cc_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_cc_deutan
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_cc_os_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_cc_os_on
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_cc_os_open
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ColorCorrectionRows
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ColorPlate
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.glyphHit
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.plateDigit
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.plateDots
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.plateFigure
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.plateGround
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ColorCorrectionSettingsTest {
    private val types = CorrectionType.entries.filter { it != CorrectionType.OFF }

    private fun str(r: org.jetbrains.compose.resources.StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun ComposeUiTest.show(
        graph: TestGraph,
        os: OsCorrection = OsCorrection.None,
        mac: Boolean = false,
        highContrast: Boolean = false,
    ) = setContent { TestHost(graph) { SettingsGroup { ColorCorrectionRows(testSettingsModel(graph), os, mac, highContrast) { true } } } }

    private fun ComposeUiTest.assertShown(tag: String, shown: Boolean) {
        if (shown) onNodeWithTag(tag).assertExists() else onNodeWithTag(tag).assertDoesNotExist()
    }

    private fun seededGraph(type: CorrectionType) = testGraph().also { runBlocking { it.prefs.set(ColorCorrectionPref, type) } }

    @Test
    fun dotLayoutIsDeterministic() {
        for (t in types) assertEquals(plateDots(t), plateDots(t))
    }

    @Test
    fun dotsDoNotOverlapAndStayInTheCircle() {
        for (t in types) {
            val dots = plateDots(t)
            assertTrue(dots.size > 100, "$t has ${dots.size} dots")
            for (d in dots) {
                val dx = d.x - 0.5f
                val dy = d.y - 0.5f
                assertTrue(sqrt(dx * dx + dy * dy) + d.r <= 0.5f + 1e-4f)
            }
            for (i in dots.indices) {
                for (j in i + 1 until dots.size) {
                    val ex = dots[i].x - dots[j].x
                    val ey = dots[i].y - dots[j].y
                    assertTrue(sqrt(ex * ex + ey * ey) >= dots[i].r + dots[j].r, "$t dots $i and $j overlap")
                }
            }
        }
    }

    @Test
    fun figureDotsFormTheDigit() {
        for (t in types) {
            val dots = plateDots(t)
            val figure = dots.count { it.figure }
            assertTrue(figure > 20 && figure < dots.size / 2, "$t figure $figure of ${dots.size}")
            assertTrue(dots.all { it.figure == glyphHit(plateDigit(t), it.x, it.y) })
        }
    }

    @Test
    fun typesShowDifferentDigits() = assertEquals(types.size, types.map { plateDigit(it) }.toSet().size)

    @Test
    fun figureAndGroundConvergeUnderTheStrongSimulation() {
        for (t in types) {
            val m = simulationMatrix(t, CorrectionIntensity.STRONG)
            val figure = plateFigure(t).map { it.corrected(m) }
            val ground = plateGround(t).map { it.corrected(m) }
            for (i in figure.indices) {
                val d = maxOf(abs(figure[i].red - ground[i].red), abs(figure[i].green - ground[i].green), abs(figure[i].blue - ground[i].blue))
                assertTrue(d < 0.1f, "$t pair $i differs by $d")
            }
        }
    }

    @Test
    fun plateIsNamedByTypeNeverTheDigit() = runComposeUiTest {
        setContent { ColorPlate(CorrectionType.DEUTERANOPIA, null) }
        onNodeWithContentDescription(str(Res.string.a11y_cc_deutan)).assertExists()
        onNodeWithContentDescription("3").assertDoesNotExist()
    }

    @Test
    fun offShowsOnlyTheTypeRow() = runComposeUiTest {
        show(testGraph())
        assertShown("cc-type", true)
        assertShown("cc-intensity", false)
        assertShown("cc-hc-note", false)
    }

    @Test
    fun intensityAppearsWhenATypeIsOn() = runComposeUiTest {
        show(seededGraph(CorrectionType.TRITANOPIA))
        waitUntil { onAllNodesWithTag("cc-intensity").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun scopeRowFollowsTheOsState() {
        val cases = listOf(
            OsCorrection.Loading to false,
            OsCorrection.None to true,
            OsCorrection.Unknown to true,
            OsCorrection.Known(false, null, kde = true) to true,
            OsCorrection.Known(false, null) to false,
            OsCorrection.Known(true, OsCorrectionType.PROTANOPIA, kde = true) to false,
        )
        for ((os, shown) in cases) {
            runComposeUiTest {
                show(testGraph(), os = os)
                assertShown("cc-scope", shown)
                assertShown("cc-os", os is OsCorrection.Known)
            }
        }
    }

    @Test
    fun loadingHidesTheOsNotes() = runComposeUiTest {
        show(seededGraph(CorrectionType.PROTANOPIA), os = OsCorrection.Loading, mac = true)
        assertShown("cc-mac-note", false)
        assertShown("cc-os", false)
        assertShown("cc-double", false)
    }

    @Test
    fun macNoteShowsOnMacOnly() = runComposeUiTest {
        show(testGraph(), os = OsCorrection.Unknown, mac = true)
        assertShown("cc-mac-note", true)
    }

    @Test
    fun noMacNoteElsewhere() = runComposeUiTest {
        show(testGraph(), os = OsCorrection.Unknown, mac = false)
        assertShown("cc-mac-note", false)
    }

    @Test
    fun osNoteNamesTheType() = runComposeUiTest {
        show(testGraph(), os = OsCorrection.Known(true, OsCorrectionType.DEUTERANOPIA))
        val text = str(Res.string.a11y_cc_os_on, str(Res.string.a11y_cc_deutan))
        waitUntil { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(str(Res.string.a11y_cc_os_open)).assertExists()
    }

    @Test
    fun osOffNote() = runComposeUiTest {
        show(testGraph(), os = OsCorrection.Known(false, null))
        onNodeWithText(str(Res.string.a11y_cc_os_off)).assertExists()
    }

    @Test
    fun doubleCorrectionNoteNeedsBothOn() = runComposeUiTest {
        show(seededGraph(CorrectionType.PROTANOPIA), os = OsCorrection.Known(true, OsCorrectionType.PROTANOPIA))
        waitUntil { onAllNodesWithTag("cc-double").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun noDoubleNoteWhenOurOwnIsOff() = runComposeUiTest {
        show(testGraph(), os = OsCorrection.Known(true, OsCorrectionType.PROTANOPIA))
        assertShown("cc-double", false)
    }

    @Test
    fun highContrastNoteNeedsATypeAndContrast() = runComposeUiTest {
        show(seededGraph(CorrectionType.DEUTERANOPIA), highContrast = true)
        waitUntil { onAllNodesWithTag("cc-hc-note").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun noContrastNoteWhenOff() = runComposeUiTest {
        show(testGraph(), highContrast = true)
        assertShown("cc-hc-note", false)
    }

    @Test
    fun pickingATypeWritesThePref() = runComposeUiTest {
        val graph = testGraph()
        show(graph)
        onNodeWithTag("cc-type").performClick()
        onNodeWithText(str(Res.string.a11y_cc_cc_hint)).assertExists()
        types.forEach { onNodeWithTag("cc-option-${it.name}").assertExists() }
        onNodeWithTag("cc-option-DEUTERANOPIA").performClick()
        waitUntil { runBlocking { graph.prefs.pref(ColorCorrectionPref).first() } == CorrectionType.DEUTERANOPIA }
        waitUntil { onAllNodesWithTag("cc-intensity").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun pickingOffHidesIntensity() = runComposeUiTest {
        val graph = seededGraph(CorrectionType.PROTANOPIA)
        show(graph)
        waitUntil { onAllNodesWithTag("cc-intensity").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("cc-type").performClick()
        onNodeWithTag("cc-option-OFF").performClick()
        waitUntil { runBlocking { graph.prefs.pref(ColorCorrectionPref).first() } == CorrectionType.OFF }
        waitUntil { onAllNodesWithTag("cc-intensity").fetchSemanticsNodes().isEmpty() }
    }
}
