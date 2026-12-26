package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

private const val DEFAULT_WORDS_PER_MINUTE = 200

// why: a reference to a whole section would fill the sheet with the chapter, so a note preview stops after a few blocks.
private const val MAX_NOTE_BLOCKS = 6

public data class BookNote(val position: BookPosition, val text: String)

/** Previews semantic EPUB/HTML notes. Ordinary internal links keep their existing navigation. */
public fun BookDocument.notePreview(currentChapter: Int, target: String, noteReference: Boolean): BookNote? {
    val fragment = target.substringAfter('#', "")
    if (fragment.isEmpty() || target.isWebUrl()) return null
    val href = target.substringBefore('#')
    val index = if (href.isEmpty()) currentChapter else chapters.indexOfFirst { it.href == href }
    val chapter = chapters.getOrNull(index) ?: return null
    val block = chapter.anchors[fragment] ?: return null
    if (!noteReference && fragment !in chapter.noteAnchors) return null
    val end = minOf(chapter.anchorEnds[fragment] ?: (block + 1), block + MAX_NOTE_BLOCKS)
    val text = chapter.blocks.subList(block, end).asSequence().map { it.text }.filter { it.isNotBlank() }.joinToString("\n\n")
    return text.takeIf { it.isNotBlank() }?.let { BookNote(BookPosition(index, block), it) }
}

public data class BookReadingTime(val chapterMinutes: Int, val bookMinutes: Int)

/** Counts words at canonical offsets once so updating the footer does not rescan the book on each page turn. */
public class BookReadingTimeIndex(private val document: BookDocument) {
    private val wordOffsets = readingUnitOffsets(document)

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
        val index = wordOffsets.asList().binarySearch(offset)
        return if (index >= 0) index else -index - 1
    }
}

private const val INITIAL_OFFSET_CAPACITY = 256

private fun readingUnitOffsets(document: BookDocument): IntArray {
    var offsets = IntArray(INITIAL_OFFSET_CAPACITY)
    var count = 0
    document.chapters.forEachIndexed { chapterIndex, chapter ->
        chapter.blocks.forEachIndexed { blockIndex, block ->
            val start = document.offsetOf(BookPosition(chapterIndex, blockIndex))
            val text = block.text
            var inWord = false
            for (index in text.indices) {
                val char = text[index]
                val cjk = char.isCjkReadingUnit()
                val wordChar = char.isLetterOrDigit()
                if (cjk || (wordChar && !inWord)) {
                    if (count == offsets.size) offsets = offsets.copyOf(offsets.size * 2)
                    offsets[count++] = start + index
                }
                inWord = wordChar && !cjk
            }
        }
    }
    return offsets.copyOf(count)
}

// why: these scripts are often written without spaces, so each character counts as a reading unit.
private fun Char.isCjkReadingUnit(): Boolean = this in '\u3041'..'\u3096' || this in '\u30A1'..'\u30FA' ||
    this in '\u3400'..'\u4DBF' || this in '\u4E00'..'\u9FFF' || this in '\uF900'..'\uFAFF'

private fun minutes(words: Int, rate: Int): Int = words / rate + if (words % rate == 0) 0 else 1

private const val MIN_SAMPLE_SECONDS = 2L
private const val MAX_SAMPLE_SECONDS = 120L
private const val SECONDS_PER_MINUTE = 60L
private const val MIN_WORDS_PER_MINUTE = 60L
private const val MAX_WORDS_PER_MINUTE = 800L
private const val PACE_WEIGHT = 5
private const val MILLIS_PER_SECOND = 1_000L

/** Smooths the rate across plausible reading advances during this reader session. */
public class BookReadingPace {
    public var wordsPerMinute: Int = DEFAULT_WORDS_PER_MINUTE
        private set

    private var windowStart: Sample? = null
    private var last: Sample? = null

    public fun reset() {
        windowStart = null
        last = null
    }

    public fun advance(index: BookReadingTimeIndex, offset: Int, elapsedMillis: Long) {
        val current = Sample(offset, elapsedMillis)
        val previous = last
        val start = windowStart
        last = current
        if (start == null || previous == null || offset < previous.offset || elapsedMillis - previous.millis > MAX_SAMPLE_SECONDS * MILLIS_PER_SECOND) {
            windowStart = current
            return
        }
        val seconds = (elapsedMillis - start.millis) / MILLIS_PER_SECOND
        if (seconds >= MIN_SAMPLE_SECONDS) {
            val words = index.wordsBetween(start.offset, offset)
            if (words > 0 || seconds > MAX_SAMPLE_SECONDS) {
                record(words, seconds)
                windowStart = current
            }
        }
    }

    private fun record(words: Int, elapsedSeconds: Long) {
        if (elapsedSeconds !in MIN_SAMPLE_SECONDS..MAX_SAMPLE_SECONDS) return
        val sample = words * SECONDS_PER_MINUTE / elapsedSeconds
        if (sample in MIN_WORDS_PER_MINUTE..MAX_WORDS_PER_MINUTE) {
            wordsPerMinute = ((wordsPerMinute * (PACE_WEIGHT - 1) + sample) / PACE_WEIGHT).toInt()
        }
    }

    private class Sample(val offset: Int, val millis: Long)
}
