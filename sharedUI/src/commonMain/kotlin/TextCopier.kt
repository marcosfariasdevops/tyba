package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch

/** A clipboard entry holding [text] as plain text. */
internal expect fun plainTextClipEntry(text: String): ClipEntry

/** A function that puts a text on the system clipboard. */
@Composable
internal fun rememberTextCopier(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) { { text -> scope.launch { clipboard.setClipEntry(plainTextClipEntry(text)) } } }
}
