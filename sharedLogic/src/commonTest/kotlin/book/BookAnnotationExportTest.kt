package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookHighlightColor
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

    @Test fun emptyJsonIsAValidArray() {
        assertEquals("[]", annotationExportJson(emptyList()))
    }
}
