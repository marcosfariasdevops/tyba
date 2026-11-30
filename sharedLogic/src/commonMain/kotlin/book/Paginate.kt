package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

// why: a line that fits exactly must not be pushed off by float rounding in the measured heights
private const val FIT_EPSILON = 0.5f

/**
 * One block of a chapter as laid out at the page width: [lineBottoms] are the bottoms of its lines from the block's top, ascending
 * (an image or a rule is one line), [lineStarts] the character in the block each line starts at (same size), [spaceBefore] the gap
 * above it when it does not open a page, [keepWithNext] for a heading, which must share its page with the next block's first line.
 */
public data class MeasuredBlock(
    val lineBottoms: List<Float>,
    val lineStarts: List<Int>,
    val spaceBefore: Float = 0f,
    val keepWithNext: Boolean = false,
)

public data class PageMark(val block: Int, val line: Int)

/** Lines [from] up to, not including, [to]; [to] is PageMark(blocks.size, 0) on the last page. */
public data class BookPageSlice(val from: PageMark, val to: PageMark)

private fun MeasuredBlock.lineHeight(line: Int): Float = lineBottoms[line] - if (line == 0) 0f else lineBottoms[line - 1]

private class PageCursor(val blocks: List<MeasuredBlock>, val pageHeight: Float) {
    val pages = ArrayList<BookPageSlice>()
    var from = PageMark(0, 0)
    var used = 0f
    var block = 0
    var line = 0

    fun fits(height: Float): Boolean = pageHeight > 0f && used + height <= pageHeight + FIT_EPSILON

    /** Start of the run of keep-with-next blocks that ends just before [block]. */
    fun runStart(): Int {
        var r = block - 1
        while (r > 0 && blocks[r - 1].keepWithNext) r--
        return r
    }

    fun restartAt(mark: PageMark) {
        pages += BookPageSlice(from, mark)
        from = mark
        used = 0f
        block = mark.block
        line = mark.line
    }

    fun step() {
        if (++line == blocks[block].lineBottoms.size) {
            block++
            line = 0
        }
    }
}

public fun paginate(blocks: List<MeasuredBlock>, pageHeight: Float): List<BookPageSlice> {
    val c = PageCursor(blocks, pageHeight)
    while (c.block < blocks.size) {
        val current = blocks[c.block]
        if (current.lineBottoms.isEmpty()) {
            c.block++
            continue
        }
        val atPageStart = c.block == c.from.block && c.line == c.from.line
        val height = current.lineHeight(c.line)
        val gap = if (c.line == 0 && !atPageStart) current.spaceBefore else 0f
        if (!atPageStart && !c.fits(gap + height)) {
            val run = if (c.line == 0 && c.block > 0 && blocks[c.block - 1].keepWithNext) c.runStart() else -1
            // A kept run that does not itself open the page moves whole; one that opens it stays, so this cannot loop.
            c.restartAt(if (run > c.from.block) PageMark(run, 0) else PageMark(c.block, c.line))
            continue
        }
        c.used += gap + height
        c.step()
    }
    c.pages += BookPageSlice(c.from, PageMark(blocks.size, 0))
    return c.pages
}

/** The page holding character [char] of block [block]; clamps to the first and last page. */
public fun List<BookPageSlice>.pageOf(blocks: List<MeasuredBlock>, block: Int, char: Int): Int {
    if (isEmpty()) return 0
    if (block >= blocks.size) return lastIndex
    if (block < 0) return 0
    val starts = blocks[block].lineStarts
    var line = 0
    for (i in starts.indices) if (starts[i] <= char) line = i
    var lo = 0
    var hi = lastIndex
    while (lo < hi) {
        val mid = (lo + hi + 1) ushr 1
        val f = this[mid].from
        if (f.block < block || (f.block == block && f.line <= line)) lo = mid else hi = mid - 1
    }
    return lo
}

/** The block and character the page starts at, for progress. */
public fun BookPageSlice.start(blocks: List<MeasuredBlock>): Pair<Int, Int> = from.block to (blocks.getOrNull(from.block)?.lineStarts?.getOrNull(from.line) ?: 0)
