package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository

/** The most pages one ask reads, one after another: a volume can have hundreds, and a source's pages may never end. */
internal const val CHAPTER_PAGES_AT_ONCE: Int = 20

/** What follows the chapters loaded so far. */
enum class ChapterListEnd {
    /** Nothing: the volume is all there. */
    ALL,

    /** Another page, which loads as the person gets to it. */
    MORE,

    /** Another page, which waits for a press: the last ask read all the pages it may and did not find what it was for. */
    PAUSED,

    /** The page that failed. */
    FAILED,
}

/**
 * The chapters loaded so far of the volume the open one is in (docs/reader.md), one release each: the open one, else the one next and previous would open.
 * [reached] says that the open one is among them; the pages between them and it are not loaded otherwise.
 */
@Immutable
data class ReaderChapterList(val items: List<PlayItem>, val reached: Boolean, val end: ChapterListEnd)

/** Loads the chapters of the volume [ref] names around the open one, [chapter]. What it loaded stays, so the list opens again where it was. */
internal class ReaderChapterWalk(private val series: SeriesRepository, private val chapter: PlayItem, private val ref: EntryRef) {
    private var walk: SectionWalk? = null
    private var releases: List<Item> = emptyList()
    private var paused = false

    private val reached: Boolean get() = walk?.items.orEmpty().any { it.id == chapter.itemId }
    private val ended: Boolean get() = walk?.let { it.cursor == null } == true

    /**
     * Reads on from the pages there are until the open chapter is reached and, with [further], until a chapter was added; [CHAPTER_PAGES_AT_ONCE] pages at most.
     * A list that paused goes on only with [further], the press it waits for, so opening it again reads nothing.
     */
    suspend fun load(further: Boolean): ReaderChapterList {
        if (paused && !further) return listed(ChapterListEnd.PAUSED)
        val had = releases.size
        fun found() = reached && (!further || releases.size > had)
        val failure = runCatchingExceptions {
            val visit = series.readerVisit(chapter.source, ref.seriesId)
            var pages = 0
            // why: a source gives a volume from its start only, a page after another, so the way to the open chapter goes through every one before it
            while (!ended && !found() && pages++ < CHAPTER_PAGES_AT_ONCE) {
                val next = walk?.more() ?: series.walk(chapter.source, ref).firstPage(chapter.itemId)
                walk = next
                releases = visit.releases(next.items, chapter.itemId)
            }
        }.exceptionOrNull()
        if (failure != null) println("(tyba.reader) chapter list failed: ${failure.errorText()}")
        val end = when {
            failure != null -> ChapterListEnd.FAILED
            ended -> ChapterListEnd.ALL
            found() -> ChapterListEnd.MORE
            else -> ChapterListEnd.PAUSED
        }
        paused = end == ChapterListEnd.PAUSED
        return listed(end)
    }

    private fun listed(end: ChapterListEnd) = ReaderChapterList(releases.map { it.toPlayItem(chapter.source, chapter.sourceId) }, reached, end)
}
