package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookHighlightColor
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

public data class BookAnnotationExportEntry(
    val book: String,
    val chapter: String?,
    val quote: String,
    val note: String?,
    val color: BookHighlightColor,
    val percent: Int,
)

/** Builds an export row for each highlight, including highlights without a note. */
public fun BookDocument.annotationExportEntries(book: String, highlights: List<BookHighlight>): List<BookAnnotationExportEntry> {
    return highlights.map { row ->
        val chapter = chapters.getOrNull(positionOf(row.startOffset).chapter)
        val percent = if (length == 0) 0 else (row.startOffset.coerceIn(0, length).toLong() * 100 / length).toInt()
        BookAnnotationExportEntry(book, chapter?.title, row.quote, row.note, row.color, percent)
    }
}

@Serializable
private data class AnnotationExportRow(
    val book: String,
    val chapter: String?,
    val quote: String,
    val note: String?,
    val color: String,
    val percent: Int,
)

private val annotationJson = Json { prettyPrint = true }

public fun annotationExportJson(entries: List<BookAnnotationExportEntry>): String = annotationJson.encodeToString(
    entries.map { AnnotationExportRow(it.book, it.chapter, it.quote, it.note, it.color.name.lowercase(), it.percent) },
)

public fun annotationExportMarkdown(entries: List<BookAnnotationExportEntry>): String = buildString {
    for (entry in entries) {
        append("## ").appendLine(entry.book.markdownLine())
        entry.chapter?.let { append("**Chapter** ").appendLine(it.markdownLine()) }
        append("**Progress** ").append(entry.percent).appendLine("%")
        append("**Color** ").appendLine(entry.color.name.lowercase())
        appendLine()
        appendQuoted(entry.quote)
        entry.note?.takeIf { it.isNotBlank() }?.let {
            appendLine()
            appendLine("**Note**")
            appendQuoted(it)
        }
        appendLine()
    }
}

private fun StringBuilder.appendQuoted(text: String) {
    text.lineSequence().forEach { append("> ").appendLine(it.markdownLine()) }
}

private fun String.markdownLine(): String = buildString {
    for (char in this@markdownLine) {
        when {
            char == '\n' || char == '\r' -> append(' ')
            char in "\\`*_{}[]<>()#+-.!|~" -> append('\\').append(char)
            else -> append(char)
        }
    }
}
