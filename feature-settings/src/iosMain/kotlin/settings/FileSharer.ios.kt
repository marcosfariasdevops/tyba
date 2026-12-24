package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.popoverPresentationController

@Composable
actual fun rememberFileSharer(): FileSharer? {
    val controller = LocalUIViewController.current
    return remember(controller) {
        FileSharer { name, _, bytes ->
            val dir = NSTemporaryDirectory().toPath() / "reports"
            val files = systemFileSystem()
            files.deleteRecursively(dir)
            files.createDirectories(dir)
            val file = dir / name
            files.write(file) { write(bytes) }
            val sheet = UIActivityViewController(listOf(NSURL.fileURLWithPath(file.toString())), null)
            // why: an iPad shows the sheet as a popover and throws without an anchor
            sheet.popoverPresentationController?.sourceView = controller.view
            controller.presentViewController(sheet, animated = true, completion = null)
        }
    }
}
