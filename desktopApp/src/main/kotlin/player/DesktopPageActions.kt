package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.sharedui.reader.PageActions
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO

/** Page actions of the comic reader on the desktop (docs/reader.md): Save writes to ~/Pictures/tyba, Copy puts the image on the clipboard. There is no share sheet. */
internal class DesktopPageActions(
    private val io: CoroutineDispatcher = Dispatchers.IO,
    // shortcut: assumes ~/Pictures like the screenshots do; a localized XDG_PICTURES_DIR is not read
    private val pictures: File = File(System.getProperty("user.home"), "Pictures/tyba"),
    private val clipboard: () -> Clipboard = { Toolkit.getDefaultToolkit().systemClipboard },
) : PageActions {
    override val canSave = true
    override val canCopy = true

    override suspend fun save(png: ByteArray, name: String): String? = withContext(io) {
        runCatching {
            val dir = pictures.apply { mkdirs() }
            val file = freeName(dir, name)
            file.writeBytes(png)
            file.absolutePath
        }.getOrNull()
    }

    override suspend fun copy(png: ByteArray, name: String): Boolean = withContext(io) {
        runCatching {
            val image = checkNotNull(ImageIO.read(ByteArrayInputStream(png))) { "the page is not an image" }
            clipboard().setContents(ImageSelection(image), null)
        }.isSuccess
    }

    /** [name] in [dir], or with " (2)", " (3)" before the extension when a page of that name is already there. */
    private fun freeName(dir: File, name: String): File {
        val stem = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var n = 1
        var file = File(dir, name)
        while (file.exists()) file = File(dir, "$stem (${++n})" + if (ext.isEmpty()) "" else ".$ext")
        return file
    }
}

private class ImageSelection(private val image: Image) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor)

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor == DataFlavor.imageFlavor

    override fun getTransferData(flavor: DataFlavor): Any = if (isDataFlavorSupported(flavor)) image else throw UnsupportedFlavorException(flavor)
}
