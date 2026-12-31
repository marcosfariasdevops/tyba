package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val LANDSCAPE = CardShape.LANDSCAPE.aspect
private val SQUARE = CardShape.SQUARE.aspect
private val PORTRAIT = CardShape.PORTRAIT.aspect

/** The rows of Recent's mixed grid (docs/ui.md): every full row fills its width at one height, whatever shapes it mixes. */
class JustifiedRowsTest {
    private val wide = 776.dp
    private val rule = RowRule(target = 200.dp, gap = 16.dp)
    private val phone = RowRule(target = 190.dp, gap = 12.dp, maxPerRow = 2)

    private fun assertNear(expected: Dp, actual: Dp) = assertTrue(abs((expected - actual).value) < 0.1f, "expected $expected, was $actual")

    private fun rowWidth(row: JustifiedRow, aspects: List<Float>, gap: Dp) = row.height * aspects.subList(row.first, row.first + row.count).sum() + gap * (row.count - 1)

    private fun mixed(count: Int, seed: Int = 7) = Random(seed).let { random -> List(count) { listOf(LANDSCAPE, SQUARE, PORTRAIT)[random.nextInt(3)] } }

    @Test fun nothingMakesNoRows() = assertEquals(emptyList(), justifiedRows(emptyList(), wide, rule))

    @Test fun everyFullRowFillsTheWidthWithinTheTargetHeight() {
        val aspects = mixed(60)
        val rows = justifiedRows(aspects, wide, rule)
        assertEquals(aspects.indices.toList(), rows.flatMap { it.first until it.first + it.count })
        for (row in rows.dropLast(1)) {
            assertTrue(row.full)
            assertNear(wide, rowWidth(row, aspects, rule.gap))
            assertTrue(row.height <= rule.target, "$row")
        }
    }

    @Test fun onlyAGridOfSeveralCardsARowIsJustified() {
        assertTrue(GridLayout(FeedDensity.AUTO, 776.dp).justified)
        assertTrue(GridLayout(FeedDensity.AUTO, 300.dp).justified, "Auto mixes shapes in one narrow column too")
        assertTrue(GridLayout(FeedDensity(columns = 3), 776.dp).justified)
        assertFalse(GridLayout(FeedDensity(columns = 1), 776.dp).justified)
        assertFalse(GridLayout(FeedDensity.LIST, 776.dp).justified)
    }

    @Test fun theApprovedRowMixesThreeShapesAtOneHeight() {
        val row = justifiedRows(listOf(LANDSCAPE, PORTRAIT, SQUARE, LANDSCAPE), wide, rule).single()
        assertEquals(4, row.count)
        assertNear(139.5.dp, row.height)
    }

    @Test fun aPageAddedAtTheEndLeavesTheRowsBeforeTheLastAsTheyWere() {
        val aspects = mixed(90)
        for (shown in 1..60) {
            val before = justifiedRows(aspects.take(shown), wide, rule)
            assertEquals(before.dropLast(1), justifiedRows(aspects, wide, rule).take(before.size - 1), "$shown cards")
        }
    }

    @Test fun aLastRowWithFewCardsGrowsToTheCapAndNoFurther() {
        val row = justifiedRows(listOf(PORTRAIT, PORTRAIT), wide, rule).single()
        assertFalse(row.full)
        assertNear(240.dp, row.height)
    }

    @Test fun aLastRowJustOverTheTargetStillFillsTheWidth() {
        val row = justifiedRows(listOf(LANDSCAPE, LANDSCAPE), wide, rule).single()
        assertTrue(row.full)
        assertNear(213.75.dp, row.height)
    }

    @Test fun aPhoneRowHoldsTwoCardsAndLeavesNoGap() {
        val aspects = listOf(PORTRAIT, PORTRAIT, LANDSCAPE, PORTRAIT, LANDSCAPE, SQUARE)
        val rows = justifiedRows(aspects, 358.dp, phone)
        assertEquals(listOf(2, 2, 2), rows.map { it.count })
        rows.forEach { assertNear(358.dp, rowWidth(it, aspects, phone.gap)) }
    }

    @Test fun aPickedColumnCountIsTheNumberOfVideosInARow() {
        for (columns in 2..5) {
            val layout = GridLayout(FeedDensity(columns = columns), 1200.dp)
            val picked = rowRule(layout, 1152.dp, compactWindow = false)
            assertEquals(columns, layout.columns)
            assertEquals(listOf(columns, columns), justifiedRows(List(columns * 2) { LANDSCAPE }, 1152.dp, picked).map { it.count })
            assertTrue(justifiedRows(mixed(40), 1152.dp, picked).all { it.count <= columns })
        }
    }

    @Test fun autoAimsAtOneHeightPerWindow() {
        assertEquals(RowRule(200.dp, 16.dp), rowRule(GridLayout(FeedDensity(), wide), wide, compactWindow = false))
        assertEquals(RowRule(190.dp, 12.dp, maxPerRow = 2), rowRule(GridLayout(FeedDensity(), 358.dp), 358.dp, compactWindow = true))
    }

    @Test fun aLargerFontMakesTheRowsTallerUpToACap() {
        val layout = GridLayout(FeedDensity(), wide)
        assertNear(260.dp, rowRule(layout, wide, compactWindow = false, fontScale = 1.3f).target)
        assertNear(300.dp, rowRule(layout, wide, compactWindow = false, fontScale = 2f).target)
        assertNear(200.dp, rowRule(layout, wide, compactWindow = false, fontScale = 0.8f).target)
    }

    @Test fun theSpansOfAFullRowAddUpToItsSlots() {
        val aspects = mixed(60)
        for (slots in listOf(792, 791, 1187)) {
            val plan = justifiedPlan(aspects, wide, rule)
            val spans = aspects.indices.map { plan.span(slots, it) }
            val _ = plan.rowStarts.zipWithNext { from, to -> assertEquals(slots, spans.subList(from, to).sum()) }
            assertTrue(spans.drop(plan.rowStarts.last()).sum() <= slots)
        }
    }

    /** A pane dragged nearly shut leaves the grid no width, and a card must still take a slot and have a size. */
    @Test fun aGridWithNoRoomStillGivesEveryCardASizeAndASlot() {
        val aspects = mixed(12)
        val picked = rowRule(GridLayout(FeedDensity(columns = 3), 0.dp), 0.dp, compactWindow = false)
        for (width in listOf((-40).dp, 0.dp, 1.dp, 20.dp)) {
            for (rule in listOf(rule, phone, picked)) {
                val plan = justifiedPlan(aspects, width, rule)
                assertEquals(aspects.size, plan.cells.size)
                assertTrue(plan.cells.all { it.width > 0.dp && it.height > 0.dp }, "$width $rule")
                for (slots in listOf(0, 1, 7)) assertTrue(aspects.indices.all { plan.span(slots, it) >= 1 }, "$width in $slots slots")
            }
        }
    }

    @Test fun aDayThatStartsMidRowIsNamedOverItsFirstCard() {
        val plan = justifiedPlan(listOf(LANDSCAPE, PORTRAIT, SQUARE, LANDSCAPE), wide, rule, dayStarts = setOf(0, 3))
        assertTrue(plan.cells.all { it.labelled })
        assertNull(plan.cells[1].labelWidth)
        // why: Today may run over its own three cards, up to the gap before Yesterday
        assertNear(plan.cells.take(3).fold(32.dp) { sum, cell -> sum + cell.width }, assertNotNull(plan.cells[0].labelWidth))
        assertNear(plan.cells[3].width, assertNotNull(plan.cells[3].labelWidth))
    }

    @Test fun aRowWithoutANewDayKeepsNoRoomForAName() {
        val plan = justifiedPlan(List(4) { LANDSCAPE } + List(4) { PORTRAIT }, wide, rule, dayStarts = setOf(0))
        assertTrue(plan.cells[0].labelled)
        assertFalse(plan.cells[4].labelled)
    }
}
