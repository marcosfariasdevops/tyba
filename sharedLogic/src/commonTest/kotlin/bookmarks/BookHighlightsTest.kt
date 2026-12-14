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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class BookHighlightsTest {
    private val item = PlayItem("books", "a", ContentType.BOOK, "Book", "https://example.org/book")

    @Test fun highlightsKeepTheirIdentityAndTextWhenRecolored() = runTest {
        val lib = testLibrary()
        val id = lib.bookmarkRepository.addHighlight(item, 5, 9, "café", BookHighlightColor.YELLOW)
        lib.bookmarkRepository.setHighlightColor(id, BookHighlightColor.GREEN)
        assertEquals(
            BookHighlight(id, item.source, item.itemId, 5, 9, "café", BookHighlightColor.GREEN),
            lib.bookmarkRepository.highlightsOf(item).first().single(),
        )
    }

    @Test fun highlightsAreScopedBySourceAndItemAndOrderedByOffset() = runTest {
        val lib = testLibrary()
        val later = lib.bookmarkRepository.addHighlight(item, 12, 16, "late", BookHighlightColor.PINK)
        val earlier = lib.bookmarkRepository.addHighlight(item, 0, 5, "early", BookHighlightColor.BLUE)
        lib.bookmarkRepository.addHighlight(item.copy(source = "other"), 0, 5, "other", BookHighlightColor.GREEN)
        lib.bookmarkRepository.addHighlight(item.copy(itemId = "other"), 0, 5, "other", BookHighlightColor.YELLOW)
        assertEquals(listOf(earlier, later), lib.bookmarkRepository.highlightsOf(item).first().map { it.id })
    }

    @Test fun deletingOneHighlightKeepsAnotherAtTheSameRange() = runTest {
        val lib = testLibrary()
        val first = lib.bookmarkRepository.addHighlight(item, 5, 9, "text", BookHighlightColor.BLUE)
        val second = lib.bookmarkRepository.addHighlight(item, 5, 9, "text", BookHighlightColor.YELLOW)
        assertNotEquals(first, second)
        lib.bookmarkRepository.deleteHighlight(first)
        assertEquals(second, lib.bookmarkRepository.highlightsOf(item).first().single().id)
    }

    @Test fun repeatedBackupMergeKeepsLocalColorAndDoesNotDuplicateTheHighlight() = runTest {
        val source = testLibrary()
        val target = testLibrary()
        val id = source.bookmarkRepository.addHighlight(item, 5, 9, "text", BookHighlightColor.BLUE)
        val backup = source.backup.export(setOf(BackupSection.PLAYLISTS))
        target.backup.restore(backup, RestoreMode.MERGE)
        target.bookmarkRepository.setHighlightColor(id, BookHighlightColor.PINK)
        target.backup.restore(backup, RestoreMode.MERGE)
        val row = target.bookmarkRepository.highlightsOf(item).first().single()
        assertEquals(id, row.id)
        assertEquals(BookHighlightColor.PINK, row.color)
        assertTrue(id.isNotBlank())
    }
}
