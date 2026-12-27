package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MeasuredBlock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Run
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.offsetOf
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val SPINE_DIVIDER_ALPHA = 0.12f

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
fun BookPage(
    book: OpenedBook,
    chapter: BookChapter,
    measured: List<MeasuredBlock>,
    slice: BookPageSlice,
    style: BookStyle,
    onLink: (Run) -> Unit,
    modifier: Modifier = Modifier,
    source: String? = null,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(Modifier.widthIn(max = style.maxColumn).fillMaxWidth().padding(horizontal = style.margin)) {
            BookSliceColumn(book, chapter, measured, slice, style, onLink, maxWidth, source)
        }
    }
}

/**
 * Two columns side by side for a dual-page spread (docs/reader.md), separated by a [BookSpreadGutter] with a spine divider.
 * Either [leftSlice] or [rightSlice] may be null on a trailing odd page.
 */
@Composable
fun BookSpreadPage(
    book: OpenedBook,
    chapter: BookChapter,
    measured: List<MeasuredBlock>,
    leftSlice: BookPageSlice?,
    rightSlice: BookPageSlice?,
    style: BookStyle,
    onLink: (Run) -> Unit,
    modifier: Modifier = Modifier,
    source: String? = null,
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Row(Modifier.widthIn(max = style.maxColumn * 2 + BookSpreadGutter).fillMaxWidth().fillMaxHeight()) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(horizontal = style.margin)) {
                if (leftSlice != null) BookSliceColumn(book, chapter, measured, leftSlice, style, onLink, maxWidth, source)
            }
            Box(Modifier.width(BookSpreadGutter).fillMaxHeight(), contentAlignment = Alignment.Center) {
                VerticalDivider(Modifier.fillMaxHeight(), thickness = 1.dp, color = style.content.copy(alpha = SPINE_DIVIDER_ALPHA))
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(horizontal = style.margin)) {
                if (rightSlice != null) BookSliceColumn(book, chapter, measured, rightSlice, style, onLink, maxWidth, source)
            }
        }
    }
}

@Composable
private fun BookSliceColumn(
    book: OpenedBook,
    chapter: BookChapter,
    measured: List<MeasuredBlock>,
    slice: BookPageSlice,
    style: BookStyle,
    onLink: (Run) -> Unit,
    columnWidth: Dp,
    source: String? = null,
) {
    val density = LocalDensity.current
    val lines = remember(slice, measured) { linesOn(slice, measured) }
    val doc = book.document
    val chapterIndex = remember(doc, chapter) { doc.chapters.indexOfFirst { it === chapter } }
    Column {
        for (part in lines) {
            val block = chapter.blocks[part.index]
            val gap = if (part.index == slice.from.block) 0.dp else density.toDpOf(measured[part.index].spaceBefore)
            val start = doc.offsetOf(BookPosition(chapterIndex, part.index))
            PageBlock(book, block, measured[part.index], part, style, onLink, columnWidth, density, start, Modifier.padding(top = gap), source)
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
    onLink: (Run) -> Unit,
    columnWidth: Dp,
    density: Density,
    blockStart: Int,
    modifier: Modifier,
    source: String? = null,
) {
    val height = density.toDpOf(measured.lineBottoms.last())
    when (block) {
        is Block.Image -> BookImage(book, block, columnWidth, density.toDpOf(measured.lineBottoms[0]), modifier, source = source)

        Block.Rule -> Box(modifier.fillMaxWidth().height(height)) { HorizontalDivider(Modifier.align(Alignment.Center)) }

        else -> {
            val text = remember(block, style, onLink) { block.annotated(style, onLink) }
            val top = if (part.first == 0) 0f else measured.lineBottoms[part.first - 1]
            val whole = part.first == 0 && part.end == measured.lineBottoms.size
            val cut = if (whole) Modifier else Modifier.cutTo(ceil(top).roundToInt(), ceil(measured.lineBottoms[part.end - 1] - top).roundToInt())
            BookInteractiveText(
                text,
                style.textStyleFor(block),
                blockStart,
                block.prefixLength(),
                modifier.fillMaxWidth().padding(start = style.indentOf(block)).then(cut),
                lines = if (whole) null else part.first until part.end,
            )
        }
    }
}
