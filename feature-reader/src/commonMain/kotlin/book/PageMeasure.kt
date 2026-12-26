package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MeasuredBlock
import kotlin.math.min

private const val PLACEHOLDER_RATIO = 2f / 3f

/** Space between the two columns in a dual-page spread (docs/reader.md). */
val BookSpreadGutter: Dp = 24.dp

/** Height reserved at the bottom of the book reader for [BookStatusBar] when enabled. */
val BookStatusBarHeight: Dp = 36.dp

/** Space above a book text column: [BookStyle.verticalMargin] plus the top system inset. */
fun bookPageTopPadding(style: BookStyle, topInset: Dp = 0.dp): Dp = style.verticalMargin + topInset

/** Space below a book text column: [BookStyle.verticalMargin], the bottom system inset and [statusReserve]. */
fun bookPageBottomPadding(style: BookStyle, bottomInset: Dp = 0.dp, statusReserve: Dp = 0.dp): Dp = style.verticalMargin + bottomInset + statusReserve

/** The width of one text column inside a page [totalWidthPx] wide: at most the style's column, less the margins on both sides. */
fun bookColumnWidthPx(totalWidthPx: Int, style: BookStyle, density: Density, spread: Boolean = false): Int = with(density) {
    val marginPx = style.margin.roundToPx()
    val maxColPx = style.maxColumn.roundToPx()
    if (!spread) {
        (min(totalWidthPx, maxColPx) - 2 * marginPx).coerceAtLeast(1)
    } else {
        val gutterPx = BookSpreadGutter.roundToPx()
        val spreadOuterPx = min(totalWidthPx, 2 * maxColPx + gutterPx)
        val slotPx = ((spreadOuterPx - gutterPx) / 2).coerceAtLeast(1)
        (slotPx - 2 * marginPx).coerceAtLeast(1)
    }
}

/** The size an image is drawn at, in pixels: its own size when known and smaller than the column, else the column wide (3:2 when unknown), at most [maxHeightPx] tall. */
fun bookImageSize(block: Block.Image, widthPx: Float, maxHeightPx: Float, density: Density): Pair<Float, Float> {
    val w = block.width
    val h = block.height
    var width = widthPx
    var height = widthPx * PLACEHOLDER_RATIO
    if (w != null && h != null && w > 0 && h > 0) {
        width = min(widthPx, w * density.density)
        height = width * h / w
    }
    if (height > maxHeightPx) {
        width *= maxHeightPx / height
        height = maxHeightPx
    }
    return width to height
}

/** The pixels a block is pushed in by, the same in the measuring and the drawing. */
fun BookStyle.indentPx(block: Block, density: Density): Int = with(density) { indentOf(block).roundToPx() }

/** One [MeasuredBlock] per block of [chapter] at the text column [widthPx] wide, ready for `paginate`. */
fun measureChapter(
    chapter: BookChapter,
    style: BookStyle,
    measurer: TextMeasurer,
    widthPx: Int,
    pageHeightPx: Float,
    density: Density,
): List<MeasuredBlock> = chapter.blocks.map { block ->
    val gap = with(density) { style.gapBefore(block).toPx() }
    when (block) {
        is Block.Image -> {
            val height = bookImageSize(block, widthPx.toFloat(), pageHeightPx, density).second
            MeasuredBlock(listOf(height), listOf(0), gap)
        }

        Block.Rule -> MeasuredBlock(listOf(with(density) { style.paragraphGap.toPx() }), listOf(0), gap)

        else -> {
            val prefix = block.prefixLength()
            val layout = measurer.measure(
                block.annotated(style) {},
                style = style.textStyleFor(block),
                constraints = Constraints(maxWidth = (widthPx - style.indentPx(block, density)).coerceAtLeast(0)),
                density = density,
            )
            MeasuredBlock(
                lineBottoms = List(layout.lineCount) { layout.getLineBottom(it) },
                lineStarts = List(layout.lineCount) { (layout.getLineStart(it) - prefix).coerceAtLeast(0) },
                spaceBefore = gap,
                keepWithNext = block is Block.Heading,
            )
        }
    }
}

fun Density.toDpOf(px: Float): Dp = with(this) { px.toDp() }
