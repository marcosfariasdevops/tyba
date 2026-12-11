package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BookMarginNotesTest {
    private val item = PlayItem("books", "a", ContentType.BOOK, "Book", "https://example.org/book")

    @Test fun aNoteCanBeEditedOrRemovedWithoutChangingTheHighlight() = runTest {
        val lib = testLibrary()
        val id = lib.addBookHighlight(item, 5, 9, "text", BookHighlightColor.BLUE)
        val original = lib.bookHighlightsOf(item).first().single()
        lib.setBookHighlightNote(id, "  First idea  ")
        assertEquals(original.copy(note = "First idea"), lib.bookHighlightsOf(item).first().single())
        lib.setBookHighlightNote(id, " ")
        assertEquals(original, lib.bookHighlightsOf(item).first().single())
    }

    @Test fun backupRoundTripPreservesNotesAndUnannotatedHighlights() = runTest {
        val source = testLibrary()
        val target = testLibrary()
        val annotated = source.addBookHighlight(item, 5, 9, "text", BookHighlightColor.BLUE)
        source.setBookHighlightNote(annotated, "First line\nSecond line")
        source.addBookHighlight(item, 10, 14, "more", BookHighlightColor.PINK)
        target.restoreBackup(source.exportBackup(setOf(BackupSection.PLAYLISTS)), RestoreMode.MERGE)
        val rows = target.bookHighlightsOf(item).first()
        assertEquals("First line\nSecond line", rows.first().note)
        assertNull(rows.last().note)
    }
}
