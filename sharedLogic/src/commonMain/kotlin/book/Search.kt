package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** A match at a stable document offset and its highlighted range within the snippet. */
public data class BookSearchMatch(val offset: Int, val snippet: String, val matchStart: Int, val matchEnd: Int)

public data class BookSearchChapter(val chapter: Int, val matches: List<BookSearchMatch>)

public data class BookSearchResults(val chapters: List<BookSearchChapter>, val hasMore: Boolean)

private const val MAX_SEARCH_MATCHES = 500
private const val SNIPPET_CONTEXT = 40
private const val CANCELLATION_INTERVAL = 1024

/** Searches rendered text in the open document, in reading order, without loading any resources. */
public suspend fun BookDocument.searchBook(
    query: String,
    maxMatches: Int = MAX_SEARCH_MATCHES,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
): BookSearchResults = withContext(dispatcher) {
    require(maxMatches > 0)
    val needle = query.trim()
    if (needle.isEmpty()) return@withContext BookSearchResults(emptyList(), false)

    val groups = mutableListOf<BookSearchChapter>()
    var remaining = maxMatches
    for ((chapterIndex, chapter) in chapters.withIndex()) {
        ensureActive()
        val matches = mutableListOf<BookSearchMatch>()
        for ((blockIndex, block) in chapter.blocks.withIndex()) {
            ensureActive()
            val text = block.text
            for (start in text.matchOffsets(needle)) {
                if (remaining == 0) {
                    if (matches.isNotEmpty()) groups += BookSearchChapter(chapterIndex, matches)
                    return@withContext BookSearchResults(groups, true)
                }
                val offset = offsetOf(BookPosition(chapterIndex, blockIndex, start))
                matches += searchSnippet(text, start, start + needle.length, offset)
                remaining--
            }
        }
        if (matches.isNotEmpty()) groups += BookSearchChapter(chapterIndex, matches)
    }
    BookSearchResults(groups, false)
}

private suspend fun String.matchOffsets(needle: String): Sequence<Int> {
    val context = currentCoroutineContext()
    return sequence {
        var start = 0
        while (start <= length - needle.length) {
            if (start % CANCELLATION_INTERVAL == 0) context.ensureActive()
            if (regionMatches(start, needle, 0, needle.length, ignoreCase = true)) {
                context.ensureActive()
                yield(start)
                start += needle.length
            } else {
                start++
            }
        }
    }
}

private fun searchSnippet(text: String, start: Int, end: Int, offset: Int): BookSearchMatch {
    var from = (start - SNIPPET_CONTEXT).coerceAtLeast(0)
    var to = end + SNIPPET_CONTEXT.coerceAtMost(text.length - end)
    if (from > 0 && text[from].isLowSurrogate()) from--
    if (to < text.length && text[to].isLowSurrogate()) to++
    val prefix = if (from > 0) "…" else ""
    val suffix = if (to < text.length) "…" else ""
    val snippet = prefix + text.substring(from, to) + suffix
    return BookSearchMatch(offset, snippet, prefix.length + start - from, prefix.length + end - from)
}
