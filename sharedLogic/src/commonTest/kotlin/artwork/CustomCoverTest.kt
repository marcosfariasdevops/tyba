package io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CUSTOM_COVER_MAX_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CoverRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** docs/library.md: a work's cover can be an image of the user's own, until they reset it. */
class CustomCoverTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)

    @Test
    fun aChosenImageStandsForTheWorkUntilReset() = runBlocking {
        val l = Library(testDatabase())
        assertNull(l.artwork.customCover("src", "w").first())
        l.artwork.setCustomCover("src", "w", png)
        assertContentEquals(png, l.artwork.customCover("src", "w").first())
        assertEquals(setOf("src" to "w"), l.artwork.customCovers().first().keys)
        assertNull(l.artwork.customCover("src", "other").first())
        l.artwork.resetCustomCover("src", "w")
        assertNull(l.artwork.customCover("src", "w").first())
    }

    @Test
    fun aFileThatIsNoImageOrTooLargeIsRefused() = runBlocking {
        val l = Library(testDatabase())
        val notImage = assertFailsWith<CoverRejected> { l.artwork.setCustomCover("src", "w", "hello".encodeToByteArray()) }
        assertEquals(CoverRejected.Reason.NOT_AN_IMAGE, notImage.reason)
        val big = assertFailsWith<CoverRejected> { l.artwork.setCustomCover("src", "w", png + ByteArray(CUSTOM_COVER_MAX_BYTES)) }
        assertEquals(CoverRejected.Reason.TOO_LARGE, big.reason)
        assertNull(l.artwork.customCover("src", "w").first())
    }
}
