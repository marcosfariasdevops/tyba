package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

private const val DEFAULT_WORDS_PER_MINUTE = 200

public data class BookNote(val position: BookPosition, val text: String)

/** Previews semantic EPUB/HTML notes. Ordinary internal links keep their existing navigation. */
public fun BookDocument.notePreview(currentChapter: Int, target: String): BookNote? {
    val fragment = target.substringAfter('#', "")
    if (fragment.isEmpty() || target.isWebUrl()) return null
    val href = target.substringBefore('#')
    val index = if (href.isEmpty()) currentChapter else chapters.indexOfFirst { it.href == href }
    val chapter = chapters.getOrNull(index) ?: return null
    val block = chapter.anchors[fragment] ?: return null
    val markedReference = target in chapters.getOrNull(currentChapter)?.noteLinks.orEmpty()
    val text = chapter.notes[fragment] ?: if (markedReference) chapter.blocks[block].text else return null
    return text.takeIf { it.isNotBlank() }?.let { BookNote(BookPosition(index, block), it) }
}

public data class BookReadingTime(val chapterMinutes: Int, val bookMinutes: Int)

/** Counts words at canonical offsets once so updating the footer does not rescan the book on each page turn. */
public class BookReadingTimeIndex(private val document: BookDocument) {
    private val wordOffsets = document.chapters.flatMapIndexed { chapterIndex, chapter ->
        chapter.blocks.flatMapIndexed { blockIndex, block ->
            val start = document.offsetOf(BookPosition(chapterIndex, blockIndex))
            wordStarts(block.text).map { start + it }
        }
    }.toIntArray()

    public fun remaining(offset: Int, wordsPerMinute: Int = DEFAULT_WORDS_PER_MINUTE): BookReadingTime {
        if (offset >= document.length) return BookReadingTime(0, 0)
        val position = document.positionOf(offset)
        val first = wordIndex(offset)
        val chapterEnd = wordIndex(document.chapterStart(position.chapter + 1))
        val rate = wordsPerMinute.coerceAtLeast(1)
        return BookReadingTime(minutes(chapterEnd - first, rate), minutes(wordOffsets.size - first, rate))
    }

    public fun wordsBetween(start: Int, end: Int): Int = (wordIndex(end) - wordIndex(start)).coerceAtLeast(0)

    private fun wordIndex(offset: Int): Int {
        val index = wordOffsets.binarySearch(offset)
        return if (index >= 0) index else -index - 1
    }
}

private fun wordStarts(text: String): List<Int> = text.indices.filter { index ->
    text[index].isLetterOrDigit() && (index == 0 || !text[index - 1].isLetterOrDigit())
}

private fun minutes(words: Int, rate: Int): Int = words / rate + if (words % rate == 0) 0 else 1

private const val MIN_SAMPLE_SECONDS = 2L
private const val MAX_SAMPLE_SECONDS = 120L
private const val SECONDS_PER_MINUTE = 60L
private const val MIN_WORDS_PER_MINUTE = 60L
private const val MAX_WORDS_PER_MINUTE = 800L
private const val PACE_WEIGHT = 5

/** Smooths the rate across plausible reading advances during this reader session. */
public class BookReadingPace {
    public var wordsPerMinute: Int = DEFAULT_WORDS_PER_MINUTE
        private set

    public fun record(words: Int, elapsedSeconds: Long) {
        if (elapsedSeconds !in MIN_SAMPLE_SECONDS..MAX_SAMPLE_SECONDS) return
        val sample = words * SECONDS_PER_MINUTE / elapsedSeconds
        if (sample in MIN_WORDS_PER_MINUTE..MAX_WORDS_PER_MINUTE) {
            wordsPerMinute = ((wordsPerMinute * (PACE_WEIGHT - 1) + sample) / PACE_WEIGHT).toInt()
        }
    }
}
