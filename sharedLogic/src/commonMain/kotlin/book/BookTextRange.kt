package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

/** Half-open interval in the reader's canonical document offsets. */
public data class BookTextRange(val start: Int, val end: Int) {
    init {
        require(start >= 0 && end >= start)
    }

    /** The part of this range in the given block, expressed in the block's coordinates. */
    public fun intersect(blockStart: Int, blockEnd: Int): BookTextRange? {
        val first = maxOf(start, blockStart)
        val last = minOf(end, blockEnd)
        return if (first < last) BookTextRange(first - blockStart, last - blockStart) else null
    }

    public companion object {
        public fun between(anchor: Int, focus: Int): BookTextRange = BookTextRange(minOf(anchor, focus), maxOf(anchor, focus))
    }
}

/** Copies the selected text in reading order, excluding generated list markers and non-text blocks. */
public fun BookDocument.selectedText(range: BookTextRange): String {
    if (range.start >= length || range.start == range.end) return ""
    val first = positionOf(range.start)
    val last = positionOf(range.end - 1)
    return buildList {
        for (chapterIndex in first.chapter..last.chapter) {
            val blocks = chapters[chapterIndex].blocks
            val from = if (chapterIndex == first.chapter) first.block else 0
            val to = if (chapterIndex == last.chapter) last.block else blocks.lastIndex
            for (blockIndex in from..to) {
                val block = blocks[blockIndex]
                val start = offsetOf(BookPosition(chapterIndex, blockIndex))
                val text = block.text
                range.intersect(start, start + text.length)?.let { add(text.substring(it.start, it.end)) }
            }
        }
    }.joinToString("\n")
}

/** Initial selection at a pointer position, measured in the same UTF-16 units as the renderer. */
public fun wordRangeAt(text: String, offset: Int): BookTextRange? {
    if (text.isEmpty()) return null
    val at = offset.coerceIn(text.indices)
    if (!text[at].isLetterOrDigit()) {
        val start = if (text[at].isLowSurrogate() && at > 0 && text[at - 1].isHighSurrogate()) at - 1 else at
        val end = if (text[start].isHighSurrogate() && start < text.lastIndex && text[start + 1].isLowSurrogate()) start + 2 else start + 1
        return BookTextRange(start, end)
    }
    var start = at
    var end = at + 1
    while (start > 0 && text[start - 1].isLetterOrDigit()) start--
    while (end < text.length && text[end].isLetterOrDigit()) end++
    return BookTextRange(start, end)
}
