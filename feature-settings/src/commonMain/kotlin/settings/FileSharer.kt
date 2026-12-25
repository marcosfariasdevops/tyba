package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineDispatcher

/** Hands a file to the user's choice of app (the share sheet); null where the platform has none, and a save dialog is used instead. */
fun interface FileSharer {
    /** Writes [bytes] off the calling thread, then shows the share sheet on it, so call from the main thread. */
    suspend fun share(name: String, mime: String, bytes: ByteArray)
}

@Composable
expect fun rememberFileSharer(ioDispatcher: CoroutineDispatcher): FileSharer?
