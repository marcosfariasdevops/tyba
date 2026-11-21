package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.addSyncedPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.resolvePlaylistLink
import io.gitlab.marcosfariasdev.tyba.ui.resources.Res
import io.gitlab.marcosfariasdev.tyba.ui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.ui.resources.playlists_import_add
import io.gitlab.marcosfariasdev.tyba.ui.resources.playlists_import_failed
import io.gitlab.marcosfariasdev.tyba.ui.resources.playlists_import_hint
import io.gitlab.marcosfariasdev.tyba.ui.resources.playlists_import_link
import io.gitlab.marcosfariasdev.tyba.ui.resources.playlists_import_title
import io.gitlab.marcosfariasdev.tyba.ui.resources.playlists_import_unknown
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ImportPlaylistDialog(library: Library, onAdded: (Long) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val add: () -> Unit = {
        if (!busy && link.isNotBlank()) scope.launch {
            busy = true
            error = null
            try {
                val found = library.resolvePlaylistLink(link)
                if (found == null) error = getString(Res.string.playlists_import_unknown)
                else {
                    onAdded(library.addSyncedPlaylist(found.first, found.second))
                    onDismiss()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = getString(Res.string.playlists_import_failed, e.shortMessage())
            } finally {
                busy = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(Res.string.playlists_import_title)) },
        text = {
            Column {
                Text(stringResource(Res.string.playlists_import_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    link, { link = it; error = null }, Modifier.fillMaxWidth().padding(top = Spacing.md),
                    label = { Text(stringResource(Res.string.playlists_import_link)) }, singleLine = true, enabled = !busy,
                    isError = error != null, supportingText = error?.let { { Text(it) } },
                )
                if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.sm))
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.playlists_import_add), Icons.Default.FileDownload, add, enabled = !busy && link.isNotBlank()) },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
