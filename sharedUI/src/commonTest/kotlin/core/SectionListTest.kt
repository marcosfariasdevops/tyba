package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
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
    @Test fun aLongNameTakesTwoLinesWholeAtEveryTextSize() = listOf(1f, 1.2f, 1.5f).forEach { scale ->
        runComposeUiTest(400, 400) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                    Column(Modifier.width(230.dp)) { SectionItem(LONG, Icons.Outlined.Devices, true, {}) }
                }
            }
            val results = mutableListOf<TextLayoutResult>()
            val text = onNodeWithText(LONG, useUnmergedTree = true)
            text.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val line = results.single()
            assertEquals(2, line.lineCount, "lines at $scale")
            assertFalse(line.isLineEllipsized(1), "cut at $scale")
            val item = onNode(hasText(LONG) and isSelectable()).getUnclippedBoundsInRoot()
            assertTrue(item.height >= text.getUnclippedBoundsInRoot().height, "the item holds its name at $scale")
        }
    }

    @Test fun aNameOfOneLineKeepsTheHeightOfTheTarget() = listOf(false to 48.dp, true to 44.dp).forEach { (desktop, height) ->
        runComposeUiTest(400, 400) {
            setContent {
                CompositionLocalProvider(LocalDesktop provides desktop) {
                    Column(Modifier.width(320.dp)) { SectionItem("Rede", Icons.Outlined.Devices, true, {}) }
                }
            }
            onNode(hasText("Rede") and isSelectable()).assertHeightIsEqualTo(height)
        }
    }
}
