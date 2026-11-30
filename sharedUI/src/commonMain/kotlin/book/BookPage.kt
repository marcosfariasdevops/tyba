package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPageSlice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MeasuredBlock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The lines of a block that a page shows: [first] up to, not including, [end]. */
private class BlockLines(val index: Int, val first: Int, val end: Int)

private fun linesOn(slice: BookPageSlice, measured: List<MeasuredBlock>): List<BlockLines> {
    val last = if (slice.to.line == 0) slice.to.block - 1 else slice.to.block
    return (slice.from.block..minOf(last, measured.lastIndex)).mapNotNull { i ->
        val first = if (i == slice.from.block) slice.from.line else 0
        val end = if (i == slice.to.block) slice.to.line else measured[i].lineBottoms.size
        if (end > first) BlockLines(i, first, end) else null
    }
}

// why: a block cut by a page is drawn whole, pushed up past its first lines and clipped to the lines the page keeps, so its lines break where the measurer broke them
private fun Modifier.cutTo(topPx: Int, heightPx: Int): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    layout(placeable.width, heightPx) { placeable.place(0, -topPx) }
}.clipToBounds()

/**
 * The lines of [chapter] that [slice] holds, drawn in a column as wide as the measuring assumed (see `bookColumnWidthPx`). [measured] is what `measureChapter`
 * returned for the same style and column.
 */
@Composable
internal fun BookPage(
    book: OpenedBook,
    chapter: BookChapter,
    measured: List<MeasuredBlock>,
    slice: BookPageSlice,
    style: BookStyle,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val lines = remember(slice, measured) { linesOn(slice, measured) }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(Modifier.widthIn(max = style.maxColumn).fillMaxWidth().padding(horizontal = style.margin)) {
            val columnWidth = maxWidth
            Column {
                for (part in lines) {
                    val block = chapter.blocks[part.index]
                    val gap = if (part.index == slice.from.block) 0.dp else density.toDpOf(measured[part.index].spaceBefore)
                    PageBlock(book, block, measured[part.index], part, style, onLink, columnWidth, density, Modifier.padding(top = gap))
                }
            }
        }
    }
}

@Composable
private fun PageBlock(
    book: OpenedBook,
    block: Block,
    measured: MeasuredBlock,
    part: BlockLines,
    style: BookStyle,
    onLink: (String) -> Unit,
    columnWidth: Dp,
    density: Density,
    modifier: Modifier,
) {
    val height = density.toDpOf(measured.lineBottoms.last())
    when (block) {
        is Block.Image -> BookImage(book, block, columnWidth, density.toDpOf(measured.lineBottoms[0]), modifier)

        Block.Rule -> Box(modifier.fillMaxWidth().height(height)) { HorizontalDivider(Modifier.align(Alignment.Center)) }

        else -> {
            val text = remember(block, style, onLink) { block.annotated(style, onLink) }
            val top = if (part.first == 0) 0f else measured.lineBottoms[part.first - 1]
            val whole = part.first == 0 && part.end == measured.lineBottoms.size
            val cut = if (whole) Modifier else Modifier.cutTo(ceil(top).roundToInt(), ceil(measured.lineBottoms[part.end - 1] - top).roundToInt())
            BasicText(text, modifier.fillMaxWidth().padding(start = style.indentOf(block)).then(cut), style = style.textStyleFor(block))
        }
    }
}
