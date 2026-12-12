package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

private const val TITLE_MAX = 80
private const val HEADING_MAX = 80
private const val UNTITLED = "Untitled"

private val spaces = Regex("""\s+""")
private const val WORD_NUMBERS = "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty"
private val numbered = Regex(
    """^(?:chapter|chap\.|part|book|cap[íi]tulo|parte|livro)\s+(?:\d+|[ivxlcdm]+|$WORD_NUMBERS)\b(.*)$""",
    RegexOption.IGNORE_CASE,
)
private val named = Regex("""^(?:prologue|epilogue|preface|foreword|introduction|pr[óo]logo|ep[íi]logo|pref[áa]cio)\s*[.:]?$""", RegexOption.IGNORE_CASE)
private val chinese = Regex("""^第[零〇一二三四五六七八九十百千万两0-9]+[章节節回卷部篇].{0,30}$""")

/** The title a book without one gets: its first non-blank line, cut short. */
internal fun firstLineTitle(text: String): String = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }?.take(TITLE_MAX) ?: UNTITLED

// why: "Chapter two is where it gets good." is prose, not a heading, so a number followed by a sentence only counts without its closing punctuation
private fun isChapterLine(line: String): Boolean {
    if (line.length > HEADING_MAX) return false
    if (named.matches(line) || chinese.matches(line)) return true
    val rest = numbered.matchEntire(line)?.groupValues?.get(1) ?: return false
    val t = rest.trim()
    return t.isEmpty() || t[0] in ".:-–—)" || t.last() !in ".!?,;"
}

/**
 * A plain text book: paragraphs split at blank lines with hard-wrapped lines joined, and a chapter starting at each line that reads "Chapter 3",
 * "Part II", "Prologue" or "第三章" on its own (docs/reader.md).
 */
public fun readPlainText(text: String): BookDocument {
    val chapters = ArrayList<BookChapter>()
    var title: String? = null
    val blocks = ArrayList<Block>()
    fun close() {
        if (blocks.isNotEmpty()) chapters += BookChapter("c${chapters.size}", title, blocks.toList())
        blocks.clear()
    }
    val lines = ArrayList<String>()
    fun paragraph() {
        if (lines.isEmpty()) return
        val joined = lines.joinToString(" ") { it.trim() }.replace(spaces, " ")
        if (lines.size == 1 && isChapterLine(joined)) {
            close()
            title = joined
            blocks += Block.Heading(1, listOf(Run(joined)))
        } else {
            blocks += Block.Paragraph(listOf(Run(joined)))
        }
        lines.clear()
    }
    for (line in text.lineSequence()) if (line.isBlank()) paragraph() else lines += line
    paragraph()
    close()
    if (chapters.isEmpty()) chapters += BookChapter("c0", null, emptyList())
    val toc = chapters.mapIndexedNotNull { i, c -> c.title?.let { TocEntry(it, i) } }
    return BookDocument(firstLineTitle(text), chapters = chapters, toc = toc)
}
