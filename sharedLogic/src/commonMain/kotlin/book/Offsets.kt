package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

// Each block takes its length plus one break after it; the counting rule is a sync format (docs/reader.md).

internal fun cumulative(sizes: List<Int>): IntArray {
    val starts = IntArray(sizes.size + 1)
    for (i in sizes.indices) starts[i + 1] = starts[i] + sizes[i]
    return starts
}

/** Index of the last of the first [count] starts that is at most [value]; [starts] is non-decreasing. */
private fun lastAtMost(starts: IntArray, count: Int, value: Int): Int {
    var lo = 0
    var hi = count - 1
    while (lo < hi) {
        val mid = (lo + hi + 1) ushr 1
        if (starts[mid] <= value) lo = mid else hi = mid - 1
    }
    return lo
}

public val BookChapter.length: Int get() = blockStarts[blocks.size]

public val BookDocument.length: Int get() = chapterStarts[chapters.size]

public fun BookDocument.chapterStart(chapter: Int): Int = chapterStarts[chapter.coerceIn(0, chapters.size)]

public fun BookDocument.offsetOf(p: BookPosition): Int {
    if (chapters.isEmpty()) return 0
    val ci = p.chapter.coerceIn(0, chapters.lastIndex)
    val chapter = chapters[ci]
    if (chapter.blocks.isEmpty()) return chapterStarts[ci]
    val bi = p.block.coerceIn(0, chapter.blocks.lastIndex)
    return chapterStarts[ci] + chapter.blockStarts[bi] + p.char.coerceIn(0, chapter.blocks[bi].length)
}

public fun BookDocument.positionOf(offset: Int): BookPosition {
    if (length == 0) return BookPosition(0, 0)
    val o = offset.coerceIn(0, length - 1)
    val ci = lastAtMost(chapterStarts, chapters.size, o)
    val chapter = chapters[ci]
    val inChapter = o - chapterStarts[ci]
    val bi = lastAtMost(chapter.blockStarts, chapter.blocks.size, inChapter)
    return BookPosition(ci, bi, inChapter - chapter.blockStarts[bi])
}
