package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookContentsEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.failed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read

/**
 * A series page's header (ADR 0019). [followed]: a SERIES subscription exists for it. [error]: series() failed and [series] is the
 * cached copy or, failing that, what the subscription knows (no sections).
 */
public data class SeriesInfo(
    val source: String,
    val series: Series,
    val followed: Boolean,
    val error: String? = null,
    /** Typed cause of [error] while in memory; cleared on success and retry. */
    val errorCause: Throwable? = null,
    /** A local book's table of contents; empty for any other series, and for a book without one. */
    val contents: List<BookContentsEntry> = emptyList(),
)

/**
 * What a series page's Continue shows (ADR 0019): [item], and [resume] when it carries on from history rather than starting the series. Not [known], [item] is the entry
 * finished last, as what follows it is more pages away than a lookup nobody asked for reads: a press looks for it with [SeriesRepository.entryToContinue].
 */
public data class SeriesContinue(val item: PlayItem, val resume: Boolean, val known: Boolean = true)

/** How far the user is in one section of a series: its entries finished and whether one is part read. */
public data class SectionReads(val finished: Int, val started: Boolean)
