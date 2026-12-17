package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_name
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PlaylistNameDialog(title: String, initial: String, confirmLabel: String, icon: ImageVector, onConfirm: (String) -> Unit, onDismiss: () -> Unit, label: String = stringResource(Res.string.playlists_name)) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
        },
        confirmButton = {
            ConfirmButton(confirmLabel, icon, {
                onDismiss()
                onConfirm(name.trim())
            }, enabled = name.isNotBlank())
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    )
}
