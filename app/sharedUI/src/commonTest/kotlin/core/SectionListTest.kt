package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val LONG = "Dispositivos, sincronização e backup"

@OptIn(ExperimentalTestApi::class)
class SectionListTest : UiTest() {
    @Test fun aLongNameIsWholeInTheListAtEveryTextSize() = listOf(1f, 1.2f, 1.5f, 2f).forEach { scale ->
        runComposeUiTest(400, 400) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                    Column(Modifier.width(230.dp)) { SectionItem(LONG, Icons.Outlined.Devices, true, {}) }
                }
            }
            // why: how many lines it takes is the platform's font's to say
            assertTrue(wholeName(scale) >= 2, "lines at $scale")
            val item = onNode(hasText(LONG) and isSelectable()).getUnclippedBoundsInRoot()
            assertTrue(item.height >= name().getUnclippedBoundsInRoot().height, "the item holds its name at $scale")
        }
    }

    @Test fun aLongNameIsWholeOnTheButtonAtEveryTextSize() = listOf(1f, 1.2f, 1.5f, 2f).forEach { scale ->
        runComposeUiTest(400, 400) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                    Column(Modifier.width(230.dp)) { SectionButton(LONG, Icons.Outlined.Devices, {}) }
                }
            }
            wholeName(scale)
            val button = onNode(hasText(LONG) and hasClickAction()).getUnclippedBoundsInRoot()
            assertTrue(button.height >= name().getUnclippedBoundsInRoot().height, "the button holds its name at $scale")
        }
    }

    private fun ComposeUiTest.name() = onNodeWithText(LONG, useUnmergedTree = true)

    /** Checks that the name shows to its last letter, and says on how many lines. */
    private fun ComposeUiTest.wholeName(scale: Float): Int {
        val results = mutableListOf<TextLayoutResult>()
        name().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { val _ = it(results) }
        val text = results.single()
        // why: only Android says that a line is ellipsized; both say where the text that shows ends and whether some of it does not fit
        assertEquals(LONG.length, text.getLineEnd(text.lineCount - 1, visibleEnd = true), "shown at $scale")
        assertFalse(text.hasVisualOverflow, "cut at $scale")
        return text.lineCount
    }

    @Test fun aRowIsAsTallAsMaterialsListItem() = runComposeUiTest(400, 400) {
        setContent {
            Column(Modifier.width(344.dp)) {
                SectionItem("Rede", Icons.Outlined.Devices, true, {}, count = 3)
                SectionItem("Tela", Icons.Outlined.Devices, false, {}, supporting = "Tema")
            }
        }
        onNode(hasText("Rede") and hasText("3") and isSelectable()).assertHeightIsEqualTo(56.dp)
        onNode(hasText("Tela") and hasText("Tema") and isSelectable()).assertHeightIsEqualTo(72.dp)
    }

    @Test fun theItemsOfAGroupAreSplitByTheSegmentedGap() = runComposeUiTest(400, 400) {
        setContent {
            Column(Modifier.width(320.dp)) {
                SectionGroup(SectionTone.PRIMARY, label = "Dados") {
                    SectionItem("Rede", Icons.Outlined.Devices, true, {})
                    SectionItem("Tela", Icons.Outlined.Devices, false, {})
                }
            }
        }
        val (first, second) = listOf("Rede", "Tela").map { onNode(hasText(it) and isSelectable()).getUnclippedBoundsInRoot() }
        assertEquals(2.dp, second.top - first.bottom)
        onNode(hasContentDescription("Dados") and isHeading()).assertExists()
    }

    @Test fun aButtonSaysWhatItsSectionHolds() = runComposeUiTest(400, 400) {
        setContent { Column(Modifier.width(360.dp)) { SectionButton("Rede", Icons.Outlined.Devices, {}, supporting = "Proxy") } }
        onNode(hasText("Rede") and hasText("Proxy") and hasClickAction()).assertHeightIsEqualTo(72.dp)
    }
}
