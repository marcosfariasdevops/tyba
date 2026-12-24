package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import kotlin.math.roundToInt

private val ROW_HEIGHT = 200.dp
private val COMPACT_ROW_HEIGHT = 190.dp
private val COMPACT_GAP = 12.dp

/** The most a row that is not full grows over its target height. */
private const val MAX_STRETCH = 1.2f

/** The most a larger font grows the rows. */
private const val MAX_FONT_GROWTH = 1.5f

/** A card this wide has room for its creator's picture and the whole meta line. */
private val ROOMY_CARD = 180.dp

/** How a justified grid fills its rows: artwork at most [target] tall unless the row already holds [maxPerRow] cards, the cards [gap] apart. */
@Immutable
data class RowRule(val target: Dp, val gap: Dp, val maxPerRow: Int = Int.MAX_VALUE)

/** Whether a grid that mixes shapes (the Feed's Recent, History) puts them in justified rows; a list, and one card per row, keep columns of one width. */
val GridLayout.justified: Boolean get() = !list && (density.columns == null || columns > 1)

/**
 * The [RowRule] of a [layout] whose rows are [width] wide (docs/ui.md). Auto aims at one row height, taller with a larger font
 * ([fontScale]), so a narrow cover still holds its words; a picked column count is the number of videos in a row and the most cards of any shape.
 */
fun rowRule(layout: GridLayout, width: Dp, compactWindow: Boolean, fontScale: Float = 1f): RowRule {
    val gap = if (compactWindow) COMPACT_GAP else Spacing.lg
    if (layout.density.columns == null) {
        val grown = fontScale.coerceIn(1f, MAX_FONT_GROWTH)
        return if (compactWindow) RowRule(COMPACT_ROW_HEIGHT * grown, gap, maxPerRow = 2) else RowRule(ROW_HEIGHT * grown, gap)
    }
    // why: a row closes at the first height within the target, so the target sits just under the height one video fewer would have
    val fewer = layout.columns - 1
    return RowRule((width - gap * (fewer - 1)) / (fewer * CardShape.LANDSCAPE.aspect) * 0.94f, gap, maxPerRow = layout.columns)
}

/** One row of a justified grid: [count] cards from [first], their artwork [height] tall; [full] when they fill the width. */
data class JustifiedRow(val first: Int, val count: Int, val height: Dp, val full: Boolean)

/**
 * Packs cards of these [aspects], in order, into rows [width] wide (docs/ui.md): a row takes cards until its artwork is within the target height, or it
 * holds the most cards it may, and then fills the width. A row is decided by the cards up to its own last one, so cards added at the end change the last row alone.
 */
fun justifiedRows(aspects: List<Float>, width: Dp, rule: RowRule): List<JustifiedRow> = buildList {
    var first = 0
    while (first < aspects.size) {
        var count = 0
        var sum = 0f
        var height: Dp
        do {
            sum += aspects[first + count++]
            height = (width - rule.gap * (count - 1)) / sum
            // why: on a width narrower than the gaps one more card would leave the artwork no height
        } while (height > rule.target && count < rule.maxPerRow && first + count < aspects.size && width > rule.gap * count)
        // why: the last row may still be waiting for cards, so it grows to the cap at most and leaves the rest of the width free
        val cap = rule.target * MAX_STRETCH
        val full = height <= cap || (count == rule.maxPerRow && count > 1)
        add(JustifiedRow(first, count, if (full) height else cap, full))
        first += count
    }
}

/**
 * A card's place in its row: the [width] and [height] of its artwork, the [inset] around it that makes the row's gaps, and the part of the row its cell
 * takes, [from] to [to]. In a row where a day starts [labelled] is set, and [labelWidth] on the cards the days start with: the room up to the next day.
 */
@Immutable
data class JustifiedCell(val width: Dp, val height: Dp, val inset: Dp, val from: Float, val to: Float, val labelled: Boolean = false, val labelWidth: Dp? = null) {
    val roomy: Boolean get() = width >= ROOMY_CARD
}

/** The [cells] of a justified grid's cards and the first card of each row ([rowStarts]), for a grid whose slots are pixels ([PixelSlots]). */
@Immutable
class JustifiedPlan(val cells: List<JustifiedCell>, val rowStarts: List<Int>, val gap: Dp) {
    /** How many of a line's [slots] card [index] takes, at least one, as the grid demands; the cards of a full row add up to all of them. */
    fun span(slots: Int, index: Int): Int = ((cells[index].to * slots).roundToInt() - (cells[index].from * slots).roundToInt()).coerceAtLeast(1)
}

/** The [justifiedRows] of [aspects] with each card's place in [width]; [dayStarts] are the cards a day begins with. */
fun justifiedPlan(aspects: List<Float>, width: Dp, rule: RowRule, dayStarts: Set<Int> = emptySet()): JustifiedPlan {
    // why: a pane dragged nearly shut leaves the rows no width at all, and a share of nothing is no number
    val room = width.coerceAtLeast(1.dp)
    val rows = justifiedRows(aspects, room, rule)
    val slots = room + rule.gap
    val cells = rows.flatMap { row ->
        val indices = row.first until row.first + row.count
        val starts = indices.runningFold(0.dp) { x, i -> x + row.height * aspects[i] + rule.gap }
        val end = if (row.full) slots else starts.last()
        val labels = indices.filter { it in dayStarts }
        indices.map { i ->
            val at = i - row.first
            JustifiedCell(
                width = row.height * aspects[i],
                height = row.height,
                inset = rule.gap / 2,
                from = starts[at] / slots,
                // why: rounding must not leave a full row a pixel short, or the next row's first card would fit in it
                to = if (row.full && i == indices.last) 1f else starts[at + 1] / slots,
                labelled = labels.isNotEmpty(),
                labelWidth = if (i in dayStarts) (labels.firstOrNull { it > i }?.let { starts[it - row.first] } ?: end) - starts[at] - rule.gap else null,
            )
        }
    }
    return JustifiedPlan(cells, rows.map { it.first }, rule.gap)
}

/** One slot per pixel, so a card's span is its width. */
internal object PixelSlots : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> = List(availableSize.coerceAtLeast(1)) { 1 }
}

/** A justified grid's card under the [day] it starts, when it does. The other cards of that row leave the same line free, so their artwork stays level. */
@Composable
fun JustifiedSlot(cell: JustifiedCell, day: String?, content: @Composable () -> Unit) = Column {
    if (cell.labelled) {
        val width = cell.labelWidth
        Text(
            day.orEmpty(),
            Modifier.padding(start = cell.inset, top = Spacing.sm).then(
                // why: a date is longer than a narrow cover, so it runs over the cards of its own day beside it
                if (day != null && width != null) Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(width).semantics { heading() } else Modifier.clearAndSetSemantics {},
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    content()
}
