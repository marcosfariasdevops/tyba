package io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BOOKMARK_NOTE_MAX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BOOK_BOOKMARK_SPAN
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BookmarkGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.bookPercent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupBookmarks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.groupBookmarksByChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.spanMillis
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookmarksTest {
    private fun item(id: String) = PlayItem("rss", id, ContentType.VIDEO, "T$id", "http://$id", "c", "Chan", "http://t/$id", 90)

    @Test fun addEditDeleteKeepItemMetadata() = runTest {
        var now = 100L
        val lib = testLibrary(clock = { now })
        val id = lib.bookmarkRepository.add(item("a"), 30_000, "  intro  ")
        val b = lib.db.bookmarks().list().single()
        assertEquals("intro", b.note)
        assertEquals("Ta", b.title)
        assertEquals("Chan", b.creatorName)
        assertEquals("http://t/a", b.thumbnail)
        assertEquals(90L, b.durationSeconds)
        assertEquals(100L, b.createdAtMillis)
        assertEquals(item("a"), b.toPlayItem())
        lib.bookmarkRepository.setNote(id, "   ")
        assertNull(lib.db.bookmarks().list().single().note)
        lib.bookmarkRepository.setNote(id, "x".repeat(500))
        assertEquals(BOOKMARK_NOTE_MAX, lib.db.bookmarks().list().single().note!!.length)
        lib.bookmarkRepository.delete(id)
        assertEquals(emptyList(), lib.db.bookmarks().list())
    }

    @Test fun aBookHoldsATextOffset() = runTest {
        val lib = testLibrary()
        assertTrue(lib.bookmarkRepository.add(item("a").copy(type = ContentType.BOOK), 5_000) >= 0)
        val b = lib.db.bookmarks().list().single()
        assertEquals(5_000L, b.positionMillis)
        assertEquals(ContentType.BOOK, b.type)
    }

    @Test fun theBookBookmarkToggleKeepsTheBookLengthForThePercent() = runTest {
        val lib = testLibrary()
        val book = item("a").copy(type = ContentType.BOOK, durationSeconds = null)
        assertTrue(lib.bookmarkRepository.toggleBook(book, 2_500, 10_000))
        val b = lib.db.bookmarks().list().single()
        assertEquals(2_500L, b.positionMillis)
        assertEquals(25, b.bookPercent)
    }

    @Test fun theBookToggleRemovesTheBookmarksOnTheVisiblePageOnly() = runTest {
        val lib = testLibrary()
        val book = item("a").copy(type = ContentType.BOOK, durationSeconds = null)
        val far = lib.bookmarkRepository.add(book, 9_000, "far")
        assertTrue(lib.bookmarkRepository.toggleBook(book, 100, 10_000))
        assertTrue(lib.bookmarkRepository.add(book, 100L + BOOK_BOOKMARK_SPAN - 1) >= 0)
        assertFalse(lib.bookmarkRepository.toggleBook(book, 100, 10_000), "a bookmark inside the visible page drops")
        assertEquals(listOf(far), lib.db.bookmarks().list().map { it.id })
        assertTrue(lib.bookmarkRepository.toggleBook(book, 100 + BOOK_BOOKMARK_SPAN, 10_000), "one past the page is another spot")
    }

    @Test fun aBookTimelineRunsToTheBookLength() {
        val book = item("a").copy(type = ContentType.BOOK)
        val rows = listOf(Bookmark(source = "rss", itemId = "a", type = ContentType.BOOK, title = "", url = "", positionMillis = 300, durationSeconds = 1_000, createdAtMillis = 0))
        assertEquals(1_000L, BookmarkGroup(book, rows).spanMillis)
        assertEquals(30, rows.single().bookPercent)
        assertEquals(0, rows.single().copy(durationSeconds = null).bookPercent)
    }

    @Test fun theLibraryItemOfABookmarkedBookShowsNoDuration() {
        val row = Bookmark(source = "rss", itemId = "a", type = ContentType.BOOK, title = "", url = "", positionMillis = 300, durationSeconds = 1_000, createdAtMillis = 0)
        assertNull(groupBookmarks(listOf(row)).single().item.durationSeconds)
    }

    @Test fun aComicChapterHoldsItsPageIndex() = runTest {
        val lib = testLibrary()
        val chapter = item("a").copy(type = ContentType.COMIC, entry = EntryRef("sr", "Comic", "v1", 1, 3.0))
        assertTrue(lib.bookmarkRepository.add(chapter, 7) >= 0)
        val b = lib.db.bookmarks().list().single()
        assertEquals(7L, b.positionMillis)
        assertEquals(ContentType.COMIC, b.type)
        assertEquals(chapter.entry, b.toPlayItem().entry)
    }

    @Test fun theChapterBookmarkToggles() = runTest {
        val lib = testLibrary()
        val chapter = item("a").copy(type = ContentType.COMIC, entry = EntryRef("sr", "Comic", "v1", 1, 3.0))
        assertTrue(lib.bookmarkRepository.toggleChapter(chapter, 4))
        assertEquals(listOf(4L), lib.db.bookmarks().list().map { it.positionMillis })
        assertFalse(lib.bookmarkRepository.toggleChapter(chapter, 4), "a second press on the page removes it")
        assertEquals(emptyList(), lib.db.bookmarks().list())
    }

    @Test fun theToggleOnlyTouchesTheBookmarksOfThatPage() = runTest {
        val lib = testLibrary()
        val chapter = item("a").copy(type = ContentType.COMIC, entry = EntryRef("sr", "Comic", "v1", 1, 3.0))
        val noted = lib.bookmarkRepository.add(chapter, 2, "keep me")
        assertTrue(lib.bookmarkRepository.toggleChapter(chapter, 6))
        assertFalse(lib.bookmarkRepository.toggleChapter(chapter, 6))
        assertEquals(listOf(noted), lib.db.bookmarks().list().map { it.id })
        assertEquals("keep me", lib.db.bookmarks().list().single().note)
    }

    @Test fun aComicTimelineRunsToItsLastBookmarkedPage() {
        fun span(vararg at: Long) = BookmarkGroup(item("a").copy(type = ContentType.COMIC), at.map { Bookmark(source = "rss", itemId = "a", type = ContentType.COMIC, title = "", url = "", positionMillis = it, createdAtMillis = 0) }).spanMillis
        assertEquals(12L, span(3, 12))
        assertEquals(1L, span(0))
    }

    @Test fun aBookmarkKeepsTheEntryOfItsItem() = runTest {
        val lib = testLibrary()
        val ref = EntryRef("sr", "Show", "s1", 1, 3.0)
        lib.bookmarkRepository.add(item("a").copy(entry = ref), 5_000)
        assertEquals(ref, lib.db.bookmarks().list().single().toPlayItem().entry)
    }

    @Test fun blankNoteAndNegativePositionAreNormalized() = runTest {
        val lib = testLibrary()
        lib.bookmarkRepository.add(item("a"), -5, "")
        val b = lib.db.bookmarks().list().single()
        assertNull(b.note)
        assertEquals(0L, b.positionMillis)
    }

    @Test fun itemBookmarksComeByPositionAndOnlyForThatItem() = runTest {
        val lib = testLibrary()
        lib.bookmarkRepository.add(item("a"), 50_000)
        lib.bookmarkRepository.add(item("a"), 10_000)
        lib.bookmarkRepository.add(item("b"), 20_000)
        assertEquals(listOf(10_000L, 50_000L), lib.bookmarkRepository.of(item("a")).first().map { it.positionMillis })
    }

    @Test fun groupsByItemNewestFirst() = runTest {
        var now = 0L
        val lib = testLibrary(clock = { now })
        now = 1
        lib.bookmarkRepository.add(item("a"), 50_000)
        now = 2
        lib.bookmarkRepository.add(item("b"), 5_000)
        now = 3
        lib.bookmarkRepository.add(item("a"), 10_000)
        val groups = groupBookmarks(lib.bookmarkRepository.all().first())
        assertEquals(listOf("a", "b"), groups.map { it.item.itemId })
        assertEquals(listOf(10_000L, 50_000L), groups[0].bookmarks.map { it.positionMillis })
    }

    private fun on(source: String, id: String, creatorId: String?, creatorName: String?, duration: Long? = 90) = PlayItem(source, id, ContentType.VIDEO, "T$id", "http://$id", creatorId, creatorName, null, duration)

    @Test fun groupsByChannelNewestFirstAndKeepsSourcesApart() = runTest {
        var now = 0L
        val lib = testLibrary(clock = { now })
        now = 1
        lib.bookmarkRepository.add(on("yt", "a", "c1", "Chan"), 1_000)
        now = 2
        lib.bookmarkRepository.add(on("pt", "b", "c1", "Chan"), 1_000)
        now = 3
        lib.bookmarkRepository.add(on("yt", "c", "c2", "Other"), 1_000)
        now = 4
        lib.bookmarkRepository.add(on("yt", "d", "c1", "Chan renamed"), 1_000)
        now = 5
        lib.bookmarkRepository.add(on("rss", "e", null, "Feed"), 1_000)
        now = 6
        lib.bookmarkRepository.add(on("rss", "f", null, "Another feed"), 1_000)
        now = 7
        lib.bookmarkRepository.add(on("rss", "g", null, "Feed"), 2_000)
        val channels = groupBookmarksByChannel(lib.bookmarkRepository.all().first())
        assertEquals(listOf("Feed", "Another feed", "Chan renamed", "Other", "Chan"), channels.map { it.name })
        assertEquals(listOf("g", "e"), channels[0].items.map { it.item.itemId })
        assertEquals(listOf("d", "a"), channels[2].items.map { it.item.itemId })
        assertEquals("pt", channels[4].source)
        assertEquals(2, channels[0].count)
        assertEquals(channels.size, channels.map { it.key }.toSet().size)
    }

    @Test fun spanIsTheDurationOrPastTheLastBookmark() {
        fun span(duration: Long?, vararg at: Long) = BookmarkGroup(on("yt", "a", "c", "C", duration), at.map { Bookmark(source = "yt", itemId = "a", type = ContentType.VIDEO, title = "", url = "", positionMillis = it, createdAtMillis = 0) }).spanMillis
        assertEquals(90_000L, span(90, 30_000))
        assertEquals(220_000L, span(null, 200_000))
        assertEquals(220_000L, span(100, 200_000))
        assertEquals(60_000L, span(null, 0))
    }
}
