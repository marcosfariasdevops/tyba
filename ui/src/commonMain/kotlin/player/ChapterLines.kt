package io.gitlab.marcosfariasdev.tyba.ui.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter

private val timestamp = Regex("""(?<!\d)(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?!\d)""")

/**
 * [description] without the lines that list [chapters]: a line goes when one of its timestamps is a chapter's start.
 * A short heading ending in ":" right above them goes too; unrelated timestamps stay, and blank runs left behind collapse to one.
 */
internal fun withoutChapterLines(description: String, chapters: List<Chapter>): String {
    if (chapters.isEmpty()) return description
    val starts = chapters.map { it.startSeconds.toLong() }.toSet()
    fun isChapterLine(line: String) = timestamp.findAll(line).any { m ->
        val (h, min, s) = m.destructured
        (h.toLongOrNull() ?: 0) * 3600 + min.toLong() * 60 + s.toLong() in starts
    }
    val lines = description.lines()
    val chapter = lines.map(::isChapterLine)
    val kept = lines.filterIndexed { i, l ->
        !chapter[i] && !(l.trim().endsWith(":") && l.length <= 40 && chapter.getOrElse(i + 1) { false })
    }
    return kept.filterIndexed { i, l -> l.isNotBlank() || (i > 0 && kept[i - 1].isNotBlank()) }.joinToString("\n").trim()
}
