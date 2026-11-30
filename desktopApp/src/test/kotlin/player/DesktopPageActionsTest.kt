package io.gitlab.marcosfariasdev.tyba.desktop.player

import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopPageActionsTest {
    private val dir = File(createTempDirectory("pages").toFile(), "tyba")
    private val clipboard = Clipboard("test")
    private val actions = DesktopPageActions(UnconfinedTestDispatcher(), dir) { clipboard }

    private fun png(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()

    @Test fun itOffersSaveAndCopyButNoShare() {
        assertTrue(actions.canSave)
        assertTrue(actions.canCopy)
        assertFalse(actions.canShare)
    }

    @Test fun savingWritesTheFileInTheFolderItMakes() = runTest {
        val bytes = png(4, 3)
        val where = checkNotNull(actions.save(bytes, "Work - Ch. 1 - p. 2.png"))
        assertEquals(File(dir, "Work - Ch. 1 - p. 2.png").absolutePath, where)
        assertContentEquals(bytes, File(where).readBytes())
    }

    @Test fun aSecondPageWithTheSameNameKeepsTheFirst() = runTest {
        val first = checkNotNull(actions.save(png(1, 1), "p.png"))
        val second = checkNotNull(actions.save(png(2, 2), "p.png"))
        val third = checkNotNull(actions.save(png(3, 3), "p.png"))
        assertEquals(listOf("p (2).png", "p (3).png", "p.png"), listOf(second, third, first).map { File(it).name }.sorted())
        assertEquals(3, dir.listFiles().orEmpty().size)
    }

    @Test fun aNameWithoutAnExtensionStillGetsANumber() = runTest {
        actions.save(png(1, 1), "page")
        assertEquals("page (2)", File(checkNotNull(actions.save(png(1, 1), "page"))).name)
    }

    @Test fun savingIntoAFileInsteadOfAFolderFailsWithoutThrowing() = runTest {
        val blocked = File(createTempDirectory("blocked").toFile(), "tyba").apply { writeText("a file") }
        assertNull(DesktopPageActions(UnconfinedTestDispatcher(), blocked) { clipboard }.save(png(1, 1), "p.png"))
    }

    @Test fun copyingPutsTheImageOnTheClipboard() = runTest {
        assertTrue(actions.copy(png(5, 2), "p.png"))
        val image = clipboard.getData(DataFlavor.imageFlavor) as java.awt.Image
        assertEquals(5, image.getWidth(null))
        assertEquals(2, image.getHeight(null))
    }

    @Test fun somethingThatIsNotAnImageIsNotCopied() = runTest {
        assertFalse(actions.copy(byteArrayOf(1, 2, 3), "p.png"))
    }
}
