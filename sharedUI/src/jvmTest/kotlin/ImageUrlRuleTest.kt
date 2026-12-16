package io.gitlab.marcosfariasdev.tyba.sharedui

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BlockedImageUrl
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OnlyAllowedImages
import io.gitlab.marcosfariasdev.tyba.sharedui.core.classify
import io.gitlab.marcosfariasdev.tyba.sharedui.core.imageAllowed
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ImageUrlRuleTest {
    private val root = Files.createTempDirectory("img-root").toFile()
    private val outside = Files.createTempDirectory("img-out").toFile()
    private val roots = listOf(root.toOkioPath())

    private fun png(dir: File) = File(dir, "a.png").also { ImageIO.write(BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", it) }

    @Test fun webUrlsAreAllowed() {
        assertTrue(imageAllowed("http://h/x.png", roots))
        assertTrue(imageAllowed("HTTPS://h/x.png", roots))
    }

    @Test fun filesAreAllowedOnlyUnderARoot() {
        val inside = File(root, "a.png")
        assertTrue(imageAllowed(inside.toURI().toString(), roots))
        assertTrue(imageAllowed(inside.path, roots))
        assertFalse(imageAllowed(File(outside, "a.png").toURI().toString(), roots))
        assertFalse(imageAllowed(File(outside, "a.png").path, roots))
        assertFalse(imageAllowed(File(root, "../" + outside.name + "/a.png").path, roots))
    }

    @Test fun dotDotInAPathThatDoesNotExistCannotEscapeARoot() {
        assertFalse(imageAllowed(File(root, "missing/../../" + outside.name + "/a.png").path, roots))
        assertFalse(imageAllowed(File(root, "missing/../../" + outside.name + "/a.png").toURI().toString(), roots))
        assertTrue(imageAllowed(File(root, "missing/../a.png").path, roots))
    }

    private fun symlinkOutside(): File? {
        val link = File(root, "link")
        return try {
            Files.createSymbolicLink(link.toPath(), outside.toPath())
            link
        } catch (_: UnsupportedOperationException) {
            null
        } catch (_: java.io.IOException) {
            null
        }
    }

    @Test fun dotDotAfterASymlinkResolvesInTheLinkTarget() {
        val link = symlinkOutside() ?: return
        assertFalse(imageAllowed(File(link, "../x").path, roots))
        assertFalse(imageAllowed(File(root, "missing/../link/../x").path, roots))
        assertFalse(imageAllowed(File(link, "y").path, roots))
    }

    @Test fun dotDotWithoutSymlinksStaysUnderTheRoot() {
        assertTrue(imageAllowed(File(root, "a/../b/c").path, roots))
        assertTrue(imageAllowed(File(root, "../" + root.name + "/x").path, roots))
    }

    @Test fun otherSchemesAndRelativePathsAreRefused() {
        listOf("content://x", "data:image/png;base64,AAAA", "jar:file:/x.jar!/a.png", "ftp://h/x.png", "x.png", "C:\\x.png", "C:/x.png")
            .forEach { assertFalse(imageAllowed(it, roots), it) }
    }

    @Test fun appMadeDataIsNotAUrl() {
        assertTrue(imageAllowed(ByteArray(1), roots))
        assertTrue(imageAllowed(null, roots))
    }

    @Test fun theLoaderRefusesFilesOutsideTheRoots() {
        val loader = ImageLoader.Builder(PlatformContext.INSTANCE).components { add(OnlyAllowedImages { roots }) }.build()
        fun run(f: File) = runBlocking { loader.execute(ImageRequest.Builder(PlatformContext.INSTANCE).data(f.toURI().toString()).build()) }
        assertIs<SuccessResult>(run(png(root)))
        val blocked = run(png(outside))
        assertIs<ErrorResult>(blocked)
        assertIs<BlockedImageUrl>(blocked.throwable)
    }

    @Test fun aBlockedUrlIsPermanent() {
        assertEquals(LoadFailure.PERMANENT, classify(BlockedImageUrl("x")))
    }
}
