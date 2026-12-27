package io.gitlab.marcosfariasdev.tyba.sharedui.playlists

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberActionRunner
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_import_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_import_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_import_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_import_link
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_import_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_import_unknown
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Asks for a playlist link and adds it through [addLink], which answers the new playlist's id, or null when no source knows the link. */
@Composable
internal fun ImportPlaylistDialog(addLink: suspend (String) -> Long?, onAdded: (Long) -> Unit, onDismiss: () -> Unit) {
    var link by remember { mutableStateOf("") }
    val adding = rememberActionRunner(describe = { getString(Res.string.playlists_import_failed, it.errorText()) })
    val add: () -> Unit = {
        if (link.isNotBlank()) {
            adding.runIfIdle {
                val added = addLink(link)
                if (added == null) {
                    adding.error = getString(Res.string.playlists_import_unknown)
                } else {
                    onAdded(added)
                    onDismiss()
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!adding.busy) onDismiss() },
        title = { Text(stringResource(Res.string.playlists_import_title)) },
        text = {
            Column {
                Text(stringResource(Res.string.playlists_import_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    link,
                    {
                        link = it
                        adding.error = null
                    },
                    Modifier.fillMaxWidth().padding(top = Spacing.md),
                    label = { Text(stringResource(Res.string.playlists_import_link)) },
                    singleLine = true,
                    enabled = !adding.busy,
                    isError = adding.error != null,
                    supportingText = adding.error?.let { { Text(it) } },
                )
                if (adding.busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.sm))
            }
        },
        confirmButton = { ConfirmButton(stringResource(Res.string.playlists_import_add), Icons.Default.FileDownload, add, enabled = !adding.busy && link.isNotBlank()) },
        dismissButton = { TextButton(onDismiss, enabled = !adding.busy) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}
