package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.ui.BiasAlignment
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStart
import kotlin.math.ceil

/** A page's pixel size; [wide] is a double-page scan, which stands alone in a spread. */
internal data class PageSize(val width: Int, val height: Int) {
    val wide: Boolean get() = width > height
}

/** Whether the paged modes show two pages side by side (docs/reader.md): [perScreen] decides, and on auto an expanded or landscape window does. */
internal fun spreads(mode: ReadingMode, perScreen: PagesPerScreen, expanded: Boolean, landscape: Boolean): Boolean = when {
    mode == ReadingMode.VERTICAL -> false
    perScreen == PagesPerScreen.ONE -> false
    perScreen == PagesPerScreen.TWO -> true
    else -> expanded || landscape
}

/**
 * The screens of a chapter: each is one page or two, listed left to right as they are drawn, so right to left puts the earlier page
 * on the right. Holds both mappings, page to screen and screen to page.
 */
internal class ReaderLayout(val screens: List<List<Int>>, private val halves: List<Int> = emptyList()) {
    // why: a split page is on two screens; the first one is where a page is found
    private val screenOfPage: IntArray = IntArray(screens.indices.sumOf { s -> if (halfOf(s) == 2) 0 else screens[s].size }).also { a ->
        screens.forEachIndexed { s, pages -> pages.forEach { p -> if (halfOf(s) != 2) a[p] = s } }
    }

    val pageCount: Int get() = screenOfPage.size

    /** 0 when [screen] shows whole pages, 1 or 2 when it shows the half of a split page read first or second (docs/reader.md). */
    fun halfOf(screen: Int): Int = halves.getOrElse(screen) { 0 }

    /** Names [screen] among the others: the pages it shows, and its half, so a split page's two screens differ. */
    fun keyOf(screen: Int): String? = screens.getOrNull(screen)?.joinToString("+")?.let { if (halfOf(screen) == 0) it else "$it/${halfOf(screen)}" }

    /** Whether [other] is the same screens split the same way. */
    fun sameAs(other: ReaderLayout): Boolean = screens == other.screens && halves == other.halves

    /** The screen that shows [page]; out of range pages clamp to the first or last screen. */
    fun screenOf(page: Int): Int = if (screenOfPage.isEmpty()) 0 else screenOfPage[page.coerceIn(0, screenOfPage.size - 1)]

    /** The screen a chapter opens on for start page [start]: the last screen for [LAST_PAGE] (a split last page's second half), else the one that shows it. */
    fun screenAtStart(start: Int): Int = if (start == LAST_PAGE) (screens.size - 1).coerceAtLeast(0) else screenOf(start)

    /** The first page of [screen] in reading order, the one progress records. */
    fun pageOf(screen: Int): Int = screens.getOrNull(screen.coerceIn(0, (screens.size - 1).coerceAtLeast(0)))?.min() ?: 0

    /** The last page of [screen] in reading order: a chapter is finished once its last screen shows. */
    fun lastPageOf(screen: Int): Int {
        val s = screen.coerceIn(0, (screens.size - 1).coerceAtLeast(0))
        val last = screens.getOrNull(s)?.max() ?: 0
        // why: the first half of a split page has not shown the page's second half yet, so it does not count the page as seen
        return if (halfOf(s) == 1) (last - 1).coerceAtLeast(0) else last
    }
}

/**
 * Where the pager has to go when the screens are re-paired from [old] to [new] while it shows or turns to screen [shown] of [old]:
 * the screen of [new] that holds the same page, or null when it is already there (the screens are the same, or that page did not move).
 * The end page past the last screen of [old] follows to the end page of [new], so a late page size never pulls the reader off it.
 * [atEnd]: the chapter was opened at its last page, so a reader still on its last screen follows to the last screen of [new].
 */
internal fun followScreen(old: ReaderLayout, new: ReaderLayout, shown: Int, atEnd: Boolean = false): Int? {
    if (old.sameAs(new)) return null
    if (shown >= old.screens.size) return new.screens.size.takeIf { it != shown }
    if (atEnd && shown == old.screens.size - 1) return (new.screens.size - 1).takeIf { it != shown }
    val target = new.screenOf(old.pageOf(shown))
    // why: re-split around the second half of a split page, the reader stays on that half
    val onSecondHalf = old.halfOf(shown) == 2 && new.halfOf(target) == 1
    return (if (onSecondHalf) target + 1 else target).takeIf { it != shown }
}

/** The start page of a chapter opened by going back past the first page of the one after it: its last (docs/player.md). */
internal const val LAST_PAGE = Int.MAX_VALUE

/** Whether a chapter opened at its end ([LAST_PAGE]) still counts as there: only a turn ([moved]) onto a screen before the last one, not a re-pair of the screens under a still pager, ends it. */
internal fun stillOpenedAtEnd(openedAtEnd: Boolean, moved: Boolean, screen: Int, screens: Int): Boolean = openedAtEnd && !(moved && screen < screens - 1)

internal fun endPagerPage(layout: ReaderLayout): Int = layout.screens.size + LEAD

// why: only the end page, with a next chapter and no chapters missing in between, opens the next chapter on a forward turn.
internal fun turnOpensNext(pagerPage: Int, direction: Int, layout: ReaderLayout, hasNext: Boolean, missing: Int): Boolean = direction > 0 && pagerPage >= endPagerPage(layout) && hasNext && missing == 0

/**
 * Pairs [sizes] (null while a page's size is unknown; such a page pairs like a portrait one) into screens. Without [spread] every page is
 * its own screen. With it, two portrait pages share a screen; a wide page stands alone and the pairing starts again after it;
 * [firstPageAlone] keeps the first page alone so the pairs match the printed book.
 */
internal fun readerLayout(sizes: List<PageSize?>, spread: Boolean, rtl: Boolean, firstPageAlone: Boolean, splitWide: Boolean = false): ReaderLayout {
    if (!spread) {
        if (!splitWide) return ReaderLayout(sizes.indices.map { listOf(it) })
        val screens = mutableListOf<List<Int>>()
        val halves = mutableListOf<Int>()
        sizes.forEachIndexed { i, size ->
            val parts = if (size?.wide == true) 2 else 1
            for (part in 1..parts) {
                screens += listOf(i)
                halves += if (parts == 1) 0 else part
            }
        }
        return ReaderLayout(screens, halves)
    }
    fun wide(i: Int) = sizes[i]?.wide == true
    val screens = mutableListOf<List<Int>>()
    var i = 0
    while (i < sizes.size) {
        val alone = wide(i) || (firstPageAlone && i == 0) || i + 1 >= sizes.size || wide(i + 1)
        if (alone) {
            screens += listOf(i)
            i++
        } else {
            screens += if (rtl) listOf(i + 1, i) else listOf(i, i + 1)
            i += 2
        }
    }
    return ReaderLayout(screens)
}

/**
 * Where a single page sits on its screen before any zoom (docs/reader.md): centred on an axis it fits, else at the top, and on the side
 * [start] picks; on auto that is the side reading starts from, the left or, in right to left, the right. [page] null (size unknown) centres.
 */
internal fun pageAlignment(fit: PageFit, start: ZoomStart, rtl: Boolean, page: PageSize?, boxWidth: Int, boxHeight: Int): BiasAlignment {
    if (page == null || page.width <= 0 || page.height <= 0 || boxWidth <= 0 || boxHeight <= 0) return BiasAlignment(0f, 0f)
    val scale = when (fit) {
        PageFit.SCREEN -> minOf(boxWidth.toFloat() / page.width, boxHeight.toFloat() / page.height)
        PageFit.WIDTH -> boxWidth.toFloat() / page.width
        PageFit.HEIGHT -> boxHeight.toFloat() / page.height
        PageFit.ORIGINAL -> 1f
    }
    val wider = page.width * scale > boxWidth + 1
    val taller = page.height * scale > boxHeight + 1
    val side = when (start) {
        ZoomStart.AUTO -> if (rtl) 1f else -1f
        ZoomStart.LEFT -> -1f
        ZoomStart.CENTER -> 0f
        ZoomStart.RIGHT -> 1f
    }
    return BiasAlignment(if (wider) side else 0f, if (taller) -1f else 0f)
}

/** A page taller than this many times its width is a strip, cut into slices in the vertical mode. */
internal const val STRIP_RATIO = 2.5f

/** The tallest slice, in decoded pixels: under Coil's default bitmap cap and Android's texture limit. */
internal const val MAX_SLICE_PX = 4096

/**
 * How many slices a page of [size] is cut into when drawn [columnPx] wide: 1 unless it is a strip, else enough that none is taller than
 * [MAX_SLICE_PX] at that width. The slices are equal fractions of the page's height.
 */
internal fun sliceCount(size: PageSize?, columnPx: Int): Int {
    if (size == null || size.width <= 0 || columnPx <= 0 || size.height <= size.width * STRIP_RATIO) return 1
    val drawnHeight = size.height.toDouble() * minOf(columnPx, size.width) / size.width
    return ceil(drawnHeight / MAX_SLICE_PX).toInt().coerceAtLeast(1)
}

/** One item of the vertical column: slice [slice] of [count] of [page] (a page that is not a strip is its one slice). */
internal data class ColumnItem(val page: Int, val slice: Int, val count: Int)

/** The vertical column's items for [sizes] drawn [columnPx] wide, with the first item of each page. */
internal class ColumnLayout(val items: List<ColumnItem>) {
    private val firstOfPage: IntArray = run {
        val pages = (items.maxOfOrNull { it.page } ?: -1) + 1
        IntArray(pages).also { a -> items.withIndex().reversed().forEach { (i, it) -> a[it.page] = i } }
    }

    /** The first item of [page], clamped to the column. */
    fun itemOf(page: Int): Int = if (firstOfPage.isEmpty()) 0 else firstOfPage[page.coerceIn(0, firstOfPage.size - 1)]

    /** The page item [index] belongs to; past the end, the last page. */
    fun pageAt(index: Int): Int = items.getOrNull(index)?.page ?: items.lastOrNull()?.page ?: 0
}

internal fun columnLayout(sizes: List<PageSize?>, columnPx: Int): ColumnLayout = ColumnLayout(sizes.flatMapIndexed { page, size -> sliceCount(size, columnPx).let { n -> (0 until n).map { ColumnItem(page, it, n) } } })
