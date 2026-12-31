package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.popoverPresentationController

@Composable
actual fun rememberFileSharer(ioDispatcher: CoroutineDispatcher): FileSharer? {
    val controller = LocalUIViewController.current
    return remember(controller, ioDispatcher) {
        // why: one at a time, so a second share does not empty the directory while the first is being written into it
        val writing = Mutex()
        FileSharer { name, _, bytes ->
            val file = writing.withLock {
                withContext(ioDispatcher) {
                    val dir = NSTemporaryDirectory().toPath() / "reports"
                    val files = systemFileSystem()
                    files.deleteRecursively(dir)
                    files.createDirectories(dir)
                    (dir / name).also { files.write(it) { write(bytes) } }
                }
            }
            val sheet = UIActivityViewController(listOf(NSURL.fileURLWithPath(file.toString())), null)
            // why: an iPad shows the sheet as a popover and throws without an anchor
            sheet.popoverPresentationController?.sourceView = controller.view
            controller.presentViewController(sheet, animated = true, completion = null)
        }
    }
}
