package io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** docs/library.md: a work's cover can be an image of the user's own, until they reset it. */
class CustomCoverTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)

    @Test
    fun aChosenImageStandsForTheWorkUntilReset() = runBlocking {
        val l = TestGraph(testDatabase())
        assertNull(l.artwork.customCover("src", "w").first())
        l.artwork.setCustomCover("src", "w", png)
        assertContentEquals(png, l.artwork.customCover("src", "w").first()?.read())
        assertEquals(setOf("src" to "w"), l.artwork.customCovers().first().keys)
        assertNull(l.artwork.customCover("src", "other").first())
        l.artwork.resetCustomCover("src", "w")
        assertNull(l.artwork.customCover("src", "w").first())
    }

    /** What the lists of works watch: which covers there are, with the bytes left on the device until one is drawn. */
    @Test
    fun aCoverIsReadWhenItIsDrawnAndIsAnotherOnceItChanges() = runBlocking {
        // why: the clock stands still, so the time alone would not tell the two images apart
        val l = TestGraph(testDatabase(), clock = { 5 })
        l.artwork.setCustomCover("src", "w", png)
        l.artwork.setCustomCover("src", "other", png)
        val before = l.artwork.customCovers().first()
        l.artwork.setCustomCover("src", "w", png.another())
        val after = l.artwork.customCovers().first()

        assertNotEquals(before["src" to "w"], after["src" to "w"])
        assertEquals(before["src" to "other"], after["src" to "other"])
        assertContentEquals(png.another(), before.getValue("src" to "w").read())

        l.artwork.resetCustomCover("src", "w")
        assertEquals(setOf("src" to "other"), l.artwork.customCovers().first().keys)
        assertNull(after.getValue("src" to "w").read())
    }

    @Test
    fun twoWorksNeverShareAKey() = runBlocking {
        val l = TestGraph(testDatabase(), clock = { 5 })
        l.artwork.setCustomCover("a:b", "c", png)
        l.artwork.setCustomCover("a", "b:c", png)
        l.artwork.setPinnedThumbnail("a", "b:c", null, png)
        val keys = l.artwork.customCovers().first().values.map { it.key } + l.artwork.pinnedThumbnails().first().values.map { it.key }
        assertEquals(3, keys.toSet().size)
    }

    // the same size and type as this image, other content
    private fun ByteArray.another() = copyOf().also { it[lastIndex] = 9 }

    @Test
    fun aFileThatIsNoImageOrTooLargeIsRefused() = runBlocking {
        val l = TestGraph(testDatabase())
        val notImage = assertFailsWith<CoverRejected> { l.artwork.setCustomCover("src", "w", "hello".encodeToByteArray()) }
        assertEquals(CoverRejected.Reason.NOT_AN_IMAGE, notImage.reason)
        val big = assertFailsWith<CoverRejected> { l.artwork.setCustomCover("src", "w", png + ByteArray(CUSTOM_COVER_MAX_BYTES)) }
        assertEquals(CoverRejected.Reason.TOO_LARGE, big.reason)
        assertNull(l.artwork.customCover("src", "w").first())
    }
}
