package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.shouldNavigateToWatchItem
import kotlin.test.Test
import kotlin.test.assertFalse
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
}
