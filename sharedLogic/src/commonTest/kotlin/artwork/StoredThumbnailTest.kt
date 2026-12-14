package io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** docs/library.md: stored variants preserve previously saved losing images, and pins round-trip on the device. */
class StoredThumbnailTest {
    @Test fun storeThumbnailVariantsPreservesPreviouslySavedVariants() = runBlocking {
        val l = Library(testDatabase())
        val bytesA = byteArrayOf(1, 2, 3)
        val bytesB = byteArrayOf(4, 5, 6)
        val bytesB2 = byteArrayOf(7, 8, 9)
        val bytesC = byteArrayOf(10, 11, 12)

        l.artwork.storeThumbnailVariants("s", "v", mapOf("a" to bytesA, "b" to bytesB))
        l.artwork.storeThumbnailVariants("s", "v", mapOf("b" to bytesB2, "c" to bytesC))

        val stored = l.artwork.storedThumbnails("s", "v").first()
        assertEquals(setOf("a", "b", "c"), stored.keys)
        assertContentEquals(bytesA, stored["a"])
        assertContentEquals(bytesB2, stored["b"])
        assertContentEquals(bytesC, stored["c"])
    }

    @Test fun pinAndClearThumbnailRoundTrip() = runBlocking {
        val l = Library(testDatabase())
        val bytes = byteArrayOf(9, 8, 7)

        assertNull(l.artwork.pinnedThumbnail("s", "v").first())
        l.artwork.setPinnedThumbnail("s", "v", "a", bytes)
        assertEquals("a", l.artwork.pinnedThumbnailRow("s", "v").first()?.variantId)
        assertContentEquals(bytes, l.artwork.pinnedThumbnail("s", "v").first())

        l.artwork.clearPinnedThumbnail("s", "v")
        assertNull(l.artwork.pinnedThumbnailRow("s", "v").first())
        assertNull(l.artwork.pinnedThumbnail("s", "v").first())
    }
}
