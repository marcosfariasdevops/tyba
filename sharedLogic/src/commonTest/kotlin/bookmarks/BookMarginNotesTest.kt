package io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BookMarginNotesTest {
    private val item = PlayItem("books", "a", ContentType.BOOK, "Book", "https://example.org/book")

    @Test fun aNoteCanBeEditedOrRemovedWithoutChangingTheHighlight() = runTest {
        val lib = testLibrary()
        val id = lib.bookmarkRepository.addHighlight(item, 5, 9, "text", BookHighlightColor.BLUE)
        val original = lib.bookmarkRepository.highlightsOf(item).first().single()
        lib.bookmarkRepository.setHighlightNote(id, "  First idea  ")
        assertEquals(original.copy(note = "First idea"), lib.bookmarkRepository.highlightsOf(item).first().single())
        lib.bookmarkRepository.setHighlightNote(id, " ")
        assertEquals(original, lib.bookmarkRepository.highlightsOf(item).first().single())
    }

    @Test fun highlightFromAnOlderBackupDecodesWithoutANote() {
        val legacy = """{"id":"legacy","source":"books","itemId":"a","startOffset":5,"endOffset":9,"quote":"text","color":"BLUE"}"""
        val highlight = Json.decodeFromString<BookHighlight>(legacy)
        assertEquals(BookHighlight("legacy", "books", "a", 5, 9, "text", BookHighlightColor.BLUE), highlight)
    }

    @Test fun backupRoundTripPreservesNotesAndUnannotatedHighlights() = runTest {
        val source = testLibrary()
        val target = testLibrary()
        val annotated = source.bookmarkRepository.addHighlight(item, 5, 9, "text", BookHighlightColor.BLUE)
        source.bookmarkRepository.setHighlightNote(annotated, "First line\nSecond line")
        source.bookmarkRepository.addHighlight(item, 10, 14, "more", BookHighlightColor.PINK)
        target.backup.restore(source.backup.export(setOf(BackupSection.PLAYLISTS)), RestoreMode.MERGE)
        val rows = target.bookmarkRepository.highlightsOf(item).first()
        assertEquals("First line\nSecond line", rows.first().note)
        assertNull(rows.last().note)
    }
}
