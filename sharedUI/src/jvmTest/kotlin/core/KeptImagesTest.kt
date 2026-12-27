package io.gitlab.marcosfariasdev.tyba.sharedui.core

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.decode.DataSource
import coil3.memory.MemoryCache
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import coil3.request.transformations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** The covers and thumbnails the user keeps on the device (docs/library.md), drawn through a Coil loader that knows nothing of them. */
class KeptImagesTest {
    private val context = PlatformContext.INSTANCE
    private val loader = ImageLoader.Builder(context).memoryCache { MemoryCache.Builder().maxSizeBytes(1L shl 20).build() }.build()
    private var reads = 0

    private fun image(key: String, bytes: ByteArray? = fixture("still.gif")) = KeptImage(key) {
        reads++
        bytes
    }

    private suspend fun load(image: KeptImage) = assertIs<SuccessResult>(loader.execute(keptImageModel(context, image))).dataSource

    @Test fun anImageIsReadOnceForAsLongAsItIsTheSame() = runTest {
        assertEquals(DataSource.DISK, load(image("first")))
        assertEquals(DataSource.MEMORY_CACHE, load(image("first")))
        assertEquals(1, reads)
        assertEquals(DataSource.DISK, load(image("second")))
        assertEquals(2, reads)
    }

    @Test fun aBlurredCopyDoesNotStandForTheImage() = runTest {
        assertIs<SuccessResult>(loader.execute(keptImageModel(context, image("first")).newBuilder().transformations(BackdropBlur(2)).build()))
        assertEquals(DataSource.DISK, load(image("first")))
    }

    @Test fun anImageThatIsGoneIsAnError() = runTest {
        assertIs<ErrorResult>(loader.execute(keptImageModel(context, image("first", null))))
    }
}
