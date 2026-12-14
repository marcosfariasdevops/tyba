package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSlot
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowChipRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.hiddenChips
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rowWidth
import io.gitlab.marcosfariasdev.tyba.sharedui.core.toggle
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.chips_more_filters
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class OverflowChipRowTest {
    private fun slot(segment: Int, width: Int, rank: Int? = 0) = ChipSlot(segment, width, rank != null, rank ?: Int.MAX_VALUE)

    @Test fun fitsWithoutHidingAnything() {
        val slots = listOf(slot(0, 50), slot(0, 50))
        assertEquals(emptySet(), hiddenChips(slots, 110, 10, 5, emptySet(), 40))
    }

    @Test fun hidesCategoriesFromTheEndThenGroupsNeverTypesAndLeavesRoomForMore() {
        val slots = listOf(slot(0, 50, 1), slot(0, 50, 1), slot(1, 50, null), slot(2, 50), slot(2, 50))
        assertEquals(setOf(4), hiddenChips(slots, 4 * 50 + 3 * 10 + 10 + 40, 10, 0, emptySet(), 40))
        assertEquals(setOf(3, 4, 1), hiddenChips(slots, 2 * 50 + 10 + 10 + 40, 10, 0, emptySet(), 40))
    }

    @Test fun neverHidesChipsThatMayNotCollapse() {
        val slots = listOf(slot(0, 100, null), slot(0, 100, null))
        assertEquals(emptySet(), hiddenChips(slots, 50, 10, 0, emptySet(), 40))
    }

    @Test fun dividersCountOnlyBetweenSegments() {
        val slots = listOf(slot(0, 50), slot(0, 50), slot(1, 50))
        assertEquals(50 + 10 + 50 + 10 + 3 + 10 + 50, rowWidth(slots, 10, 3, setOf(1)))
        assertEquals(50 + 10 + 50 + 10 + 50, rowWidth(slots, 10, 3, emptySet()))
    }

    @Test fun overflowGoesBehindFilterIconAndAPickStaysInline() = runComposeUiTest {
        var picked by mutableStateOf(setOf<String>())
        val names = (1..12).map { "Category $it" }
        setContent {
            TestHost(testGraph(), shell = testShell(expanded = true)) {
                Box(Modifier.width(360.dp)) {
                    OverflowChipRow(listOf(ChipSegment(names.map { n -> RowChip(n, n in picked) { FilterChip(n in picked, { picked = picked.toggle(n) }, { Text(n) }) } }, 0, "Categories")))
                }
            }
        }
        val more = onNodeWithTag("chips-more")
        more.assertExists()
        more.assertIsNotSelected()
        onNodeWithText("+", substring = true).assertDoesNotExist()
        onNodeWithText("Category 12").assertDoesNotExist()
        more.performClick()
        waitForIdle()
        more.assertIsSelected()
        onNodeWithText("Categories").assertExists()
        onNodeWithText("Category 12").performClick()
        assertEquals(setOf("Category 12"), picked)
        waitForIdle()
        onAllNodesWithText("Category 12").onFirst().assertExists()
        val hiddenNow = onNodeWithTag("chips-more").fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        val count = Regex("\\d+").find(hiddenNow)!!.value.toInt()
        assertEquals(runBlocking { getString(Res.string.chips_more_filters, count) }, hiddenNow)
        onNodeWithTag("chips-more").assertIsSelected()
    }

    @Test fun compactOverflowOpensAllFiltersInBottomSheet() = runComposeUiTest {
        var picked by mutableStateOf(setOf<String>())
        val names = (1..12).map { "Category $it" }
        setContent {
            TestHost(testGraph(), shell = testShell()) {
                Box(Modifier.width(360.dp)) {
                    OverflowChipRow(listOf(ChipSegment(names.map { n -> RowChip(n, n in picked) { FilterChip(n in picked, { picked = picked.toggle(n) }, { Text(n) }) } }, 0, "Categories")))
                }
            }
        }
        onNodeWithTag("chips-more").performClick()
        waitForIdle()
        onNodeWithText("Categories").assertExists()
        onAllNodesWithText("Category 1").onFirst().assertExists()
        onNodeWithText("Category 12").performClick()
        assertEquals(setOf("Category 12"), picked)
    }

    @Test fun noMoreChipWhenEverythingFits() = runComposeUiTest {
        setContent {
            TestHost(testGraph()) {
                Box(Modifier.width(1200.dp)) {
                    OverflowChipRow(listOf(ChipSegment(listOf("A", "B").map { n -> RowChip(n, false) { FilterChip(false, {}, { Text(n) }) } }, 0)))
                }
            }
        }
        onNodeWithTag("chips-more").assertDoesNotExist()
        onNodeWithText("B").assertExists()
    }
}
