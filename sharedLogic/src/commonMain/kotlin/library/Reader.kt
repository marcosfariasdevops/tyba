package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookAlignmentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookColumnWidthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookCustomFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookHyphenationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMarginsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookParagraphSpacingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookStatusBarPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSizePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookThemePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.localPages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.math.ceil
import kotlin.math.floor

/** The source answers no `pages` call, so its chapters cannot be opened (API 1.26.0). */
public class PagesUnsupported(public val source: String) : IllegalStateException("$source cannot open chapters")

/**
 * A chapter's page images: the downloaded pages first (file URIs, ADR 0010) unless [forDownload], else from the cache while fresh
 * (docs/network.md, [ReusePagesPref]), else from the source and stored. Throws [PagesUnsupported] for a source without `pages`.
 */
public suspend fun Library.chapterPages(source: String, itemId: String, forDownload: Boolean = false): Pages = (if (forDownload) null else localPages(source, itemId)) ?: cachedOrFetch(CacheEntry.pages(source, itemId)) {
    callSource(source) { if (!it.hasPages()) throw PagesUnsupported(source) else it.pages(itemId) }
}

/** The gap between pages in vertical mode. */
public enum class PageGap { NONE, SMALL, LARGE }

/** How many pages the paged modes show side by side; [AUTO] follows the window (docs/reader.md). */
public enum class PagesPerScreen { AUTO, ONE, TWO }

/** How a page is scaled to the window; [ORIGINAL] draws it at its own pixel size. */
public enum class PageFit { SCREEN, WIDTH, HEIGHT, ORIGINAL }

/** Which side a paged page wider than the window opens at: the reading side ([AUTO]), or a fixed one (docs/reader.md). */
public enum class ZoomStart { AUTO, LEFT, CENTER, RIGHT }

/** What shows behind the pages; [THEME] follows the app's surface colour. */
public enum class ReaderBackground { BLACK, WHITE, GRAY, THEME }

/**
 * Where a tap turns a page (docs/reader.md): at the left and right edges ([EDGES]), the same swapped ([INVERTED]), nowhere but the bars ([OFF]),
 * on the left column and top band back and the right column and bottom band on ([L_SHAPED]), on a narrow left strip back and everywhere
 * below the top strip on ([KINDLE]), or on each side of a thin middle strip ([LEFT_RIGHT]). A stored name keeps its meaning.
 */
public enum class TapZones { EDGES, INVERTED, OFF, L_SHAPED, KINDLE, LEFT_RIGHT }

/** What a tap on the page does. */
public enum class TapAction { MENU, PREVIOUS, NEXT }

/** The reading mode for a work with no choice of its own and a source with no hint. */
public val ReadingModePref: Pref<ReadingMode> = enumPref("reader.mode", PrefScope.SYNCED, ReadingMode.PAGED_LTR)
public val PageGapPref: Pref<PageGap> = enumPref("reader.gap", PrefScope.SYNCED, PageGap.NONE)
public val PagesPerScreenPref: Pref<PagesPerScreen> = enumPref("reader.pagesPerScreen", PrefScope.SYNCED, PagesPerScreen.AUTO)
public val PageFitPref: Pref<PageFit> = enumPref("reader.fit", PrefScope.SYNCED, PageFit.SCREEN)
public val ZoomStartPref: Pref<ZoomStart> = enumPref("reader.zoomStart", PrefScope.SYNCED, ZoomStart.AUTO)
public val ReaderBackgroundPref: Pref<ReaderBackground> = enumPref("reader.background", PrefScope.SYNCED, ReaderBackground.BLACK)
public val TapZonesPref: Pref<TapZones> = enumPref("reader.tapZones", PrefScope.SYNCED, TapZones.EDGES)

/** Whether the overlay that shows the tap zones has been shown on this device; it shows once, the first time a reader opens (docs/reader.md). */
public val TapZonesSeenPref: Pref<Boolean> = boolPref("device.reader.tapZonesSeen", PrefScope.DEVICE, false)

/** Whether "7 / 20" stays on screen while the reader's bars are hidden. */
public val PageChipPref: Pref<Boolean> = boolPref("reader.pageChip", PrefScope.SYNCED, true)

/** Whether the next chapter passes over chapters already finished in history (off by default, docs/reader.md). */
public val SkipReadPref: Pref<Boolean> = boolPref("reader.skipRead", PrefScope.SYNCED, false)

/** Whether the first page of a chapter stands alone in a spread, so the pairs match the printed book. */
public val FirstPageAlonePref: Pref<Boolean> = boolPref("reader.firstPageAlone", PrefScope.SYNCED, true)

/** Whether a double-page scan on a narrow window shows as two halves, one after the other, rather than shrunk to fit (docs/reader.md). */
public val SplitWidePagesPref: Pref<Boolean> = boolPref("reader.splitWide", PrefScope.SYNCED, true)

/** Whether the blank margins around each page are trimmed (docs/reader.md). */
public val CropBordersPref: Pref<Boolean> = boolPref("reader.cropBorders", PrefScope.SYNCED, false)

/** Whether pages are drawn in gray. */
public val GrayscalePref: Pref<Boolean> = boolPref("reader.grayscale", PrefScope.SYNCED, false)

/** Whether pages are drawn with inverted colours, for reading in the dark. */
public val InvertColorsPref: Pref<Boolean> = boolPref("reader.invert", PrefScope.SYNCED, false)

/** How much a black layer darkens the pages, apart from the screen's own brightness. */
public enum class PageDim(public val alpha: Float) { OFF(0f), LOW(0.25f), MEDIUM(0.5f), HIGH(0.7f) }

public val PageDimPref: Pref<PageDim> = enumPref("reader.dim", PrefScope.SYNCED, PageDim.OFF)

/** Whether the reader hides the system bars (Android) or fills the screen (desktop). */
public val ReaderFullscreenPref: Pref<Boolean> = boolPref("reader.fullscreen", PrefScope.SYNCED, false)

/** The mode the user picked for one work; null (the default) means none yet. */
public fun workReadingModePref(source: String, seriesId: String): Pref<ReadingMode?> = Pref("reader.work.$source.$seriesId.mode", PrefScope.SYNCED, null, { it?.key.orEmpty() }) { ReadingMode.of(it) }

/** The comic and the book reader settings a work can hold its own value of, next to its [workReadingModePref]; their defaults are in Settings > Reader (docs/reader.md, docs/reader.md). */
public val WorkReaderPrefs: List<Pref<*>> = listOf(
    PageGapPref, PagesPerScreenPref, PageFitPref, ZoomStartPref, FirstPageAlonePref, ReaderBackgroundPref, PageChipPref, TapZonesPref, SkipReadPref,
    SplitWidePagesPref, CropBordersPref, GrayscalePref, InvertColorsPref, PageDimPref, ReaderFullscreenPref,
    ReaderOrientationPref, VolumeKeysPref,
    BookFlowPref, BookPagesPerScreenPref, BookFontPref, BookCustomFontPref, BookTextSizePref, BookAlignmentPref, BookHyphenationPref, BookLineSpacingPref, BookParagraphSpacingPref, BookMarginsPref, BookColumnWidthPref, BookThemePref, BookStatusBarPref,
)

/**
 * The work's own value of the reader setting [default], one of [WorkReaderPrefs]; null (the default) follows [default] (docs/reader.md).
 * The mode has [workReadingModePref], which stores the extension API's key.
 */
public fun <T : Any> workReaderPref(default: Pref<T>, source: String, seriesId: String): Pref<T?> {
    require(default in WorkReaderPrefs) { "${default.key} is not a per-work reader setting" }
    return Pref(workKey(default, source, seriesId), PrefScope.SYNCED, null, { it?.let(default.encode).orEmpty() }) { default.decode(it) }
}

/** The work's value of [default], else [default] itself, following both as they change. */
public fun <T : Any> Library.workReaderSetting(default: Pref<T>, source: String, seriesId: String): Flow<T> = combine(pref(workReaderPref(default, source, seriesId)), pref(default)) { work, global -> work ?: global }

private fun workKey(default: Pref<*>, source: String, seriesId: String) = "reader.work.$source.$seriesId.${default.key.removePrefix("reader.")}"

private fun workKeys(source: String, seriesId: String) = listOf(workReadingModePref(source, seriesId).key) + WorkReaderPrefs.map { workKey(it, source, seriesId) }

/** Whether the work holds a value of its own for any reader setting, the mode included. */
public fun Library.workReaderOverridden(source: String, seriesId: String): Flow<Boolean> = combine(workKeys(source, seriesId).map { db.settings().observe(it) }) { values -> values.any { it != null } }

/** Drops every value the work holds, the mode included, so it follows Settings > Reader again. */
public suspend fun Library.resetWorkReader(source: String, seriesId: String) {
    workKeys(source, seriesId).forEach { db.settings().delete(it) }
}

/** The user's pick for the work, else the source's hint, else the global default (docs/reader.md). */
public fun effectiveReadingMode(perWork: ReadingMode?, sourceHint: ReadingMode?, global: ReadingMode): ReadingMode = perWork ?: sourceHint ?: global

/** The mode to read the work in, following the per-work pick and the global default as they change. */
public fun Library.readingMode(source: String, seriesId: String, sourceHint: ReadingMode?): Flow<ReadingMode> = combine(pref(workReadingModePref(source, seriesId)), pref(ReadingModePref)) { work, global -> effectiveReadingMode(work, sourceHint, global) }

/** A rectangle of the page area, as fractions of its width and height (0 at the left and top), where a tap does [action]. */
public data class TapRegion(val left: Float, val top: Float, val right: Float, val bottom: Float, val action: TapAction)

/**
 * The page area split into the regions of [zones] (docs/reader.md, docs/reader.md), covering it exactly once; what [tapAction] looks up and the
 * zones overlay draws. A column ([ReadingMode.VERTICAL]) has one axis, so every layout but [TapZones.OFF] and [TapZones.INVERTED] scrolls
 * on the top and bottom thirds there. The paged layouts are drawn for left to right and mirrored for right to left.
 */
public fun tapRegions(zones: TapZones, mode: ReadingMode): List<TapRegion> {
    if (mode == ReadingMode.VERTICAL && zones != TapZones.OFF) {
        val (back, on) = if (zones == TapZones.INVERTED) TapAction.NEXT to TapAction.PREVIOUS else TapAction.PREVIOUS to TapAction.NEXT
        return listOf(TapRegion(0f, 0f, 1f, THIRD, back), TapRegion(0f, THIRD, 1f, 1 - THIRD, TapAction.MENU), TapRegion(0f, 1 - THIRD, 1f, 1f, on))
    }
    val ltr = when (zones) {
        TapZones.EDGES -> sides(EDGE_ZONE, TapAction.PREVIOUS, TapAction.NEXT)

        TapZones.INVERTED -> sides(EDGE_ZONE, TapAction.NEXT, TapAction.PREVIOUS)

        TapZones.LEFT_RIGHT -> sides(HALF_ZONE, TapAction.PREVIOUS, TapAction.NEXT)

        TapZones.L_SHAPED -> listOf(
            TapRegion(0f, 0f, THIRD, 1f, TapAction.PREVIOUS),
            TapRegion(1 - THIRD, 0f, 1f, 1f, TapAction.NEXT),
            TapRegion(THIRD, 0f, 1 - THIRD, THIRD, TapAction.PREVIOUS),
            TapRegion(THIRD, 1 - THIRD, 1 - THIRD, 1f, TapAction.NEXT),
            TapRegion(THIRD, THIRD, 1 - THIRD, 1 - THIRD, TapAction.MENU),
        )

        TapZones.KINDLE -> listOf(
            TapRegion(0f, 0f, 1f, KINDLE_TOP, TapAction.MENU),
            TapRegion(0f, KINDLE_TOP, KINDLE_BACK, 1f, TapAction.PREVIOUS),
            TapRegion(KINDLE_BACK, KINDLE_TOP, 1f, 1f, TapAction.NEXT),
        )

        TapZones.OFF -> listOf(TapRegion(0f, 0f, 1f, 1f, TapAction.MENU))
    }
    return if (mode == ReadingMode.PAGED_RTL) ltr.map { it.copy(left = 1 - it.right, right = 1 - it.left) } else ltr
}

private fun sides(width: Float, left: TapAction, right: TapAction) = listOf(
    TapRegion(0f, 0f, width, 1f, left),
    TapRegion(width, 0f, 1 - width, 1f, TapAction.MENU),
    TapRegion(1 - width, 0f, 1f, 1f, right),
)

/**
 * The action for a tap at ([x], [y]) as fractions of the page area (docs/reader.md, docs/reader.md): the action of the [tapRegions] it lands in.
 * Edge taps follow the reading direction.
 */
public fun tapAction(zones: TapZones, mode: ReadingMode, x: Float, y: Float): TapAction = tapRegions(zones, mode).firstOrNull { x >= it.left && x < it.right && y >= it.top && y < it.bottom }?.action ?: TapAction.MENU

/** The share of the width at each side that turns the page on a tap in the paged modes. */
public const val EDGE_ZONE: Float = 0.3f

private const val THIRD = 1f / 3

/** The share of the width at each side that turns the page in [TapZones.LEFT_RIGHT]; the strip between shows the bars. */
private const val HALF_ZONE = 0.4f

/** The height of the strip at the top that shows the bars in [TapZones.KINDLE], and the width of the strip at the left that goes back. */
private const val KINDLE_TOP = 0.15f
private const val KINDLE_BACK = 0.2f

/**
 * How many whole chapter numbers lie strictly between [from] and [to]: 3 to 5 misses one (4), 12.5 to 14 misses one (13), 12 to 12.5 none.
 * Zero when a number is unknown or the numbering restarts ([to] not above [from]).
 */
public fun missingChapters(from: Double?, to: Double?): Int {
    if (from == null || to == null || to <= from) return 0
    return (ceil(to).toInt() - 1 - floor(from).toInt()).coerceAtLeast(0)
}

/** How many entries [nextUnreadEntry] passes over at most, so a long finished run costs a bounded number of section reads. */
private const val SKIP_READ_MAX_STEPS = 200

/** Like [nextEntry], passing over entries already finished in history (the reader's "skip read chapters"); null when every later one is. */
public suspend fun Library.nextUnreadEntry(source: String, ref: EntryRef, currentId: String, visit: ChapterVisit? = null): Item? {
    var at = currentId
    var from = ref
    repeat(SKIP_READ_MAX_STEPS) {
        val next = nextEntry(source, from, at, visit) ?: return null
        if (db.history().get(source, next.id)?.finished != true) return next
        at = next.id
        from = next.entry ?: from
    }
    return null
}
