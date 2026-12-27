package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch

expect fun plainTextClipEntry(text: String): ClipEntry

/** The text of a copied entry; null when it holds none. */
internal expect fun ClipEntry.plainText(): String?

@Composable
fun rememberTextCopier(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) { { text -> scope.launch { clipboard.setClipEntry(plainTextClipEntry(text)) } } }
}

/** Hands the copied text to [onText]; nothing happens while the clipboard holds none. */
@Composable
fun rememberTextPaster(onText: (String) -> Unit): () -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(onText)
    return remember(clipboard, scope) { { scope.launch { clipboard.getClipEntry()?.plainText()?.let { current(it) } } } }
}
