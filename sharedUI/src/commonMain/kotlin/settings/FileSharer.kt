package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable

/** Hands a file to the user's choice of app (the share sheet); null where the platform has none, and a save dialog is used instead. */
internal fun interface FileSharer {
    fun share(name: String, mime: String, bytes: ByteArray)
}

@Composable
internal expect fun rememberFileSharer(): FileSharer?
