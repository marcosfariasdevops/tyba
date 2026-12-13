package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WatchNavigationTest {
    private val chapter = WireItem("source", "chapter-1", ContentType.COMIC, "First chapter", "")

    @Test
    fun joiningOpensTheItemWhenNoMediaScreenIsVisible() {
        assertTrue(shouldNavigateToWatchItem(chapter, null))
    }

    @Test
    fun metadataChangesDoNotReopenTheSameItem() {
        assertFalse(shouldNavigateToWatchItem(chapter, chapter.copy(title = "New title")))
    }

    @Test
    fun anotherChapterOrSourceOpensInTheReader() {
        assertTrue(shouldNavigateToWatchItem(chapter, chapter.copy(itemId = "chapter-2")))
        assertTrue(shouldNavigateToWatchItem(chapter, chapter.copy(source = "mirror")))
        assertTrue(shouldNavigateToWatchItem(chapter, chapter.copy(type = ContentType.BOOK)))
    }

    @Test
    fun aClosedReaderCanReopenTheCurrentSessionItemFromTheLibrary() = runTest {
        val library = testLibrary()
        val watch = library.watchTogether
        val player = testPlayerUi(library)
        watch.host()
        try {
            val session = assertNotNull(watch.session.value)
            val position = ReaderPosition(4, 300)
            session.command(Command.Open(chapter, reader = position))
            player.open(chapter.toPlayItem())
            assertEquals(chapter.itemId, player.reading?.itemId)
            assertEquals(position.section, player.readingStartPage)

            val book = chapter.copy(itemId = "book", type = ContentType.BOOK)
            session.command(Command.Open(book, positionMillis = 2_500))
            player.open(book.toPlayItem())
            assertEquals(book.itemId, player.readingBook?.itemId)
            assertEquals(2_500, player.readingBookStart)
            assertEquals(null, player.readingBookWatchStart)
        } finally {
            watch.end()
        }
    }
}
