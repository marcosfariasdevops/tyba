package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightColor
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookAnnotationExportTest {
    private val entry = BookAnnotationExportEntry(
        book = "A [Book]",
        chapter = "Chapter one",
        quote = "First line\nSecond line",
        note = "Remember [this](https://example.invalid).",
        color = BookHighlightColor.BLUE,
        percent = 35,
    )

    @Test fun jsonPreservesAllFieldsAndHighlightsWithoutNotes() {
        val content = annotationExportJson(listOf(entry, entry.copy(note = null)))
        val rows = Json.parseToJsonElement(content).jsonArray
        val first = rows.first().jsonObject
        assertEquals(entry.book, first.getValue("book").jsonPrimitive.content)
        assertEquals(entry.chapter, first.getValue("chapter").jsonPrimitive.content)
        assertEquals(entry.quote, first.getValue("quote").jsonPrimitive.content)
        assertEquals(entry.note, first.getValue("note").jsonPrimitive.content)
        assertEquals("blue", first.getValue("color").jsonPrimitive.content)
        assertEquals("35", first.getValue("percent").jsonPrimitive.content)
        assertEquals("null", rows.last().jsonObject.getValue("note").toString())
    }

    @Test fun markdownQuotesEachLineAndEscapesMarkupInUserText() {
        val content = annotationExportMarkdown(listOf(entry))
        assertTrue(content.contains("A \\[Book\\]"))
        assertTrue(content.contains("> First line\n> Second line"))
        assertTrue(content.contains("\\[this\\]"))
        assertTrue(content.contains("35%"))
    }

    @Test fun exportUsesTheChaptersAndOffsetsOfTheOpenDocument() {
        val document = BookDocument(
            "Book",
            chapters = listOf(
                BookChapter("one", "First", listOf(Block.Paragraph(listOf(Run("abcd"))))),
                BookChapter("two", "Second", listOf(Block.Paragraph(listOf(Run("efgh"))))),
            ),
        )
        val highlights = listOf(
            BookHighlight("one", "books", "item", 0, 1, "a", BookHighlightColor.BLUE, note = "Remember"),
            BookHighlight("two", "books", "item", document.chapterStart(1), document.chapterStart(1) + 1, "e", BookHighlightColor.PINK),
        )
        assertEquals(
            listOf(
                BookAnnotationExportEntry("Book", "First", "a", "Remember", BookHighlightColor.BLUE, 0),
                BookAnnotationExportEntry("Book", "Second", "e", null, BookHighlightColor.PINK, 50),
            ),
            document.annotationExportEntries("Book", highlights),
        )
    }

    @Test fun emptyJsonIsAValidArray() {
        assertEquals("[]", annotationExportJson(emptyList()))
    }
}
