package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

@Composable
actual fun rememberFileSharer(ioDispatcher: CoroutineDispatcher): FileSharer? {
    val context = LocalContext.current
    return remember(context, ioDispatcher) {
        // why: one at a time, so a second share does not empty the directory while the first is being written into it
        val writing = Mutex()
        FileSharer { name, mime, bytes ->
            val uri = writing.withLock {
                withContext(ioDispatcher) {
                    val dir = File(context.cacheDir, "reports").apply {
                        deleteRecursively()
                        mkdirs()
                    }
                    val file = File(dir, name).apply { writeBytes(bytes) }
                    FileProvider.getUriForFile(context, "${context.packageName}.reports", file)
                }
            }
            val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
