package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.download.localPages
import io.gitlab.marcosfariasdev.tyba.core.extension.callSource
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** The source answers no `pages` call, so its chapters cannot be opened (API 1.26.0). */
public class PagesUnsupported(public val source: String) : IllegalStateException("$source cannot open chapters")

/**
 * A chapter's page images: the downloaded pages first (file URIs, ADR 0079) unless [forDownload], else from the cache while fresh
 * (ADR 0062, [ReusePagesPref]), else from the source and stored. Throws [PagesUnsupported] for a source without `pages`.
 */
public suspend fun Library.chapterPages(source: String, itemId: String, forDownload: Boolean = false): Pages =
    (if (forDownload) null else localPages(source, itemId)) ?: cachedOrFetch(CacheEntry.pages(source, itemId)) {
        callSource(source) { if (!it.hasPages()) throw PagesUnsupported(source) else it.pages(itemId) }
    }

/** The gap between pages in vertical mode. */
public enum class PageGap { NONE, SMALL, LARGE }

/** How many pages the paged modes show side by side; [AUTO] follows the window (ADR 0069). */
public enum class PagesPerScreen { AUTO, ONE, TWO }

/** How a page is scaled to the window. */
public enum class PageFit { SCREEN, WIDTH, HEIGHT }

/** The reading mode for a work with no choice of its own and a source with no hint. */
public val ReadingModePref: Pref<ReadingMode> = enumPref("reader.mode", PrefScope.SYNCED, ReadingMode.PAGED_LTR)
public val PageGapPref: Pref<PageGap> = enumPref("reader.gap", PrefScope.SYNCED, PageGap.NONE)
public val PagesPerScreenPref: Pref<PagesPerScreen> = enumPref("reader.pagesPerScreen", PrefScope.SYNCED, PagesPerScreen.AUTO)
public val PageFitPref: Pref<PageFit> = enumPref("reader.fit", PrefScope.SYNCED, PageFit.SCREEN)

/** Whether the first page of a chapter stands alone in a spread, so the pairs match the printed book. */
public val FirstPageAlonePref: Pref<Boolean> = boolPref("reader.firstPageAlone", PrefScope.SYNCED, true)

/** The mode the user picked for one work; null (the default) means none yet. */
public fun workReadingModePref(source: String, seriesId: String): Pref<ReadingMode?> =
    Pref("reader.work.$source.$seriesId.mode", PrefScope.SYNCED, null, { it?.key.orEmpty() }) { ReadingMode.of(it) }

/** The user's pick for the work, else the source's hint, else the global default (ADR 0069). */
public fun effectiveReadingMode(perWork: ReadingMode?, sourceHint: ReadingMode?, global: ReadingMode): ReadingMode = perWork ?: sourceHint ?: global

/** The mode to read the work in, following the per-work pick and the global default as they change. */
public fun Library.readingMode(source: String, seriesId: String, sourceHint: ReadingMode?): Flow<ReadingMode> =
    combine(pref(workReadingModePref(source, seriesId)), pref(ReadingModePref)) { work, global -> effectiveReadingMode(work, sourceHint, global) }
