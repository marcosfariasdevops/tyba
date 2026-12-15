package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FINISHED_FRACTION
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RESUME_MAX_FRACTION
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RESUME_MIN_LENGTH_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RESUME_MIN_MILLIS

/** A comic chapter's place for a label: [page] is 1-based, as in "p. 8/20". */
public data class PageLabel(val page: Int, val count: Int)

/**
 * How far a user is into one item, whatever the type: time for video, music, podcast and live, pages for a comic (docs/reader.md, whose rows hold the
 * page index and page count where the time columns are), text offset and text length for a book (docs/reader.md). Ask it, never do maths on the raw columns.
 */
public interface Progress {
    /** Seen to the end: the row says so, or for a comic its last page was seen. */
    public val finished: Boolean

    /** 0..1 for a progress bar: 1 when [finished]; null when there is nothing to show yet. */
    public val fraction: Float?

    /**
     * Where to start playing, in milliseconds: 0 when finished, live, a comic, under [RESUME_MIN_MILLIS], past [RESUME_MAX_FRACTION] of the
     * length, or for an item shorter than [RESUME_MIN_LENGTH_MILLIS] (a song or a clip plays again from the start).
     */
    public val resumeMillis: Long

    /** The page to open a comic on (0-based): 0 when finished, never opened or not a comic. */
    public val resumePage: Int

    /** "p. 8/20" parts for a comic read part way; null for anything else, a finished chapter or an unknown page count. */
    public val pageLabel: PageLabel?

    /** The text offset to open a book on: 0 when finished or not a book. */
    public val resumeOffset: Int

    /** 0..100 for a book read part way, null otherwise. */
    public val percent: Int?

    public companion object {
        /** From a history row's columns: [positionMillis] and [durationMillis] hold a page and a page count when [type] is a comic. */
        public fun of(type: ContentType, positionMillis: Long, durationMillis: Long?, finished: Boolean = false): Progress = when (type.measure) {
            Measure.PAGES -> PageProgress(positionMillis, durationMillis, finished)
            Measure.TEXT -> TextProgress(positionMillis, durationMillis, finished)
            Measure.TIME -> TimeProgress(type, positionMillis, durationMillis, finished)
        }

        /** No row yet. */
        public fun none(type: ContentType): Progress = of(type, 0, null)

        /** True when the position has passed [FINISHED_FRACTION] of the length, or a comic is on its last page. */
        public fun reached(type: ContentType, positionMillis: Long, durationMillis: Long?): Boolean = when {
            !type.resumes -> false
            type.measure == Measure.PAGES -> durationMillis != null && durationMillis > 0 && positionMillis >= durationMillis - 1
            else -> durationMillis != null && durationMillis > 0 && positionMillis >= durationMillis * FINISHED_FRACTION
        }
    }
}

private class TimeProgress(val type: ContentType, val position: Long, val duration: Long?, override val finished: Boolean) : Progress {
    override val fraction: Float? = when {
        finished -> 1f
        duration != null && duration > 0 && position > 0 -> (position.toFloat() / duration).coerceIn(0f, 1f)
        else -> null
    }
    override val resumeMillis: Long = if (!type.resumes || finished || position <= RESUME_MIN_MILLIS || tooShortOrNearEnd()) 0 else position

    private fun tooShortOrNearEnd(): Boolean = duration != null && duration > 0 && (duration < RESUME_MIN_LENGTH_MILLIS || position >= duration * RESUME_MAX_FRACTION)
    override val resumePage: Int = 0
    override val pageLabel: PageLabel? = null
    override val resumeOffset: Int = 0
    override val percent: Int? = null
}

private class PageProgress(val index: Long, val count: Long?, flag: Boolean) : Progress {
    override val finished: Boolean = flag || Progress.reached(ContentType.COMIC, index, count)
    override val fraction: Float? = when {
        finished -> 1f
        count != null && count > 0 -> ((index + 1).toFloat() / count).coerceIn(0f, 1f)
        else -> null
    }
    override val resumeMillis: Long = 0
    override val resumePage: Int = if (finished) 0 else index.toInt().coerceAtLeast(0)
    override val pageLabel: PageLabel? = count?.takeIf { it > 0 && !finished }?.let { PageLabel(index.toInt() + 1, it.toInt()) }
    override val resumeOffset: Int = 0
    override val percent: Int? = null
}

private class TextProgress(val offset: Long, val length: Long?, flag: Boolean) : Progress {
    override val finished: Boolean = flag || Progress.reached(ContentType.BOOK, offset, length)
    override val fraction: Float? = when {
        finished -> 1f
        length != null && length > 0 -> (offset.toFloat() / length).coerceIn(0f, 1f)
        else -> null
    }
    override val resumeMillis: Long = 0
    override val resumePage: Int = 0
    override val pageLabel: PageLabel? = null
    override val resumeOffset: Int = if (finished) 0 else offset.toInt().coerceAtLeast(0)
    override val percent: Int? = if (finished) null else fraction?.let { (it * 100).toInt() }
}

/** This row's [Progress]. */
public val HistoryEntry.progress: Progress get() = Progress.of(type, positionMillis, durationMillis, finished)

/** This part's [Progress]; parts are time-based, [type] is the item's. */
public fun PartProgress.progress(type: ContentType): Progress = Progress.of(type, positionMillis, durationMillis, finished)
