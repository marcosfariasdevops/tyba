package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BookHighlightsTest {
    private val item = PlayItem("books", "a", ContentType.BOOK, "Book", "https://example.org/book")

    @Test fun highlightsKeepTheirIdentityAndTextWhenRecolored() = runTest {
        val lib = testLibrary()
        val id = lib.addBookHighlight(item, 5, 9, "café", BookHighlightColor.YELLOW)
        lib.setBookHighlightColor(id, BookHighlightColor.GREEN)
        assertEquals(
            BookHighlight(id, item.source, item.itemId, 5, 9, "café", BookHighlightColor.GREEN),
            lib.bookHighlightsOf(item).first().single(),
        )
    }

    @Test fun highlightsAreScopedBySourceAndItemAndOrderedByOffset() = runTest {
        val lib = testLibrary()
        val later = lib.addBookHighlight(item, 12, 16, "late", BookHighlightColor.PINK)
        val earlier = lib.addBookHighlight(item, 0, 5, "early", BookHighlightColor.BLUE)
        lib.addBookHighlight(item.copy(source = "other"), 0, 5, "other", BookHighlightColor.GREEN)
        lib.addBookHighlight(item.copy(itemId = "other"), 0, 5, "other", BookHighlightColor.YELLOW)
        assertEquals(listOf(earlier, later), lib.bookHighlightsOf(item).first().map { it.id })
    }

    @Test fun deletingOneHighlightKeepsAnotherAtTheSameRange() = runTest {
        val lib = testLibrary()
        val first = lib.addBookHighlight(item, 5, 9, "text", BookHighlightColor.BLUE)
        val second = lib.addBookHighlight(item, 5, 9, "text", BookHighlightColor.YELLOW)
        assertNotEquals(first, second)
        lib.deleteBookHighlight(first)
        assertEquals(second, lib.bookHighlightsOf(item).first().single().id)
    }

    @Test fun repeatedBackupMergeKeepsLocalColorAndDoesNotDuplicateTheHighlight() = runTest {
        val source = testLibrary()
        val target = testLibrary()
        val id = source.addBookHighlight(item, 5, 9, "text", BookHighlightColor.BLUE)
        val backup = source.exportBackup(setOf(BackupSection.PLAYLISTS))
        target.restoreBackup(backup, RestoreMode.MERGE)
        target.setBookHighlightColor(id, BookHighlightColor.PINK)
        target.restoreBackup(backup, RestoreMode.MERGE)
        val row = target.bookHighlightsOf(item).first().single()
        assertEquals(id, row.id)
        assertEquals(BookHighlightColor.PINK, row.color)
        assertTrue(id.isNotBlank())
    }
}
