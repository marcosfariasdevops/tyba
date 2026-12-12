package io.gitlab.marcosfariasdev.tyba.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextRange
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.offsetOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.positionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.text
import java.text.BreakIterator
import java.util.Locale
import java.util.UUID

internal data class SpokenSentence(val chapter: Int, val range: BookTextRange, val text: String)

internal fun BookDocument.spokenSentences(offset: Int, locale: Locale, maxChars: Int): Sequence<SpokenSentence> = sequence {
    val first = positionOf(offset)
    val breaks = BreakIterator.getSentenceInstance(locale)
    for (chapter in first.chapter until chapters.size) {
        val blocks = chapters[chapter].blocks
        val start = if (chapter == first.chapter) first.block else 0
        for (block in start until blocks.size) {
            val text = blocks[block].text
            if (text.isBlank()) continue
            val base = offsetOf(BookPosition(chapter, block))
            breaks.setText(text)
            var from = breaks.first()
            var until = breaks.next()
            while (until != BreakIterator.DONE) {
                if (base + until > offset) {
                    yieldAll(
                        sentenceParts(text, from, until, maxChars).map { range ->
                            SpokenSentence(chapter, BookTextRange(base + range.start, base + range.end), text.substring(range.start, range.end))
                        }.filter { it.range.end > offset },
                    )
                }
                from = until
                until = breaks.next()
            }
        }
    }
}

/** The system imposes a character limit even when a single sentence exceeds it. */
private fun sentenceParts(text: String, from: Int, until: Int, maxChars: Int): Sequence<BookTextRange> = sequence {
    require(maxChars >= 2)
    var start = from
    while (start < until) {
        while (start < until && text[start].isWhitespace()) start++
        val limit = start + minOf(maxChars, until - start)
        val end = if (limit < until) {
            val wordBreak = (limit downTo start + 1).firstOrNull { text[it].isWhitespace() }
            wordBreak ?: if (text[limit].isLowSurrogate()) limit - 1 else limit
        } else {
            limit
        }
        var trimmed = end
        while (trimmed > start && text[trimmed - 1].isWhitespace()) trimmed--
        if (trimmed > start) yield(BookTextRange(start, trimmed))
        start = end
    }
}

internal class SpeechCursor(private val sentences: Iterator<SpokenSentence>) {
    var current: SpokenSentence? = sentences.takeNext()
        private set
    private var active: String? = null

    fun begin(): String = UUID.randomUUID().toString().also { active = it }

    fun accepts(token: String): Boolean = token == active

    fun interrupt() {
        active = null
    }

    fun finish(token: String, stopAtChapterEnd: Boolean): Boolean {
        if (!accepts(token)) return false
        interrupt()
        val chapter = current?.chapter
        current = sentences.takeNext()?.takeUnless { stopAtChapterEnd && it.chapter != chapter }
        return current != null
    }
}

private fun Iterator<SpokenSentence>.takeNext(): SpokenSentence? = if (hasNext()) next() else null
