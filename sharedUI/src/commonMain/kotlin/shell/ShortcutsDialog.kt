package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FixedShortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.group
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_none
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_title
import org.jetbrains.compose.resources.stringResource

/** Every app and player shortcut, grouped, with the keys in effect under [keymap]. */
@Composable
internal fun ShortcutsDialog(keymap: Keymap = Keymap.Default, onDismiss: () -> Unit) = AdaptiveDialog(
    stringResource(CoreRes.string.shortcuts_title),
    onDismiss,
    confirmButton = { ConfirmButton(stringResource(Res.string.shortcuts_close), Icons.Default.Close, onDismiss) },
    tag = "shortcuts-dialog",
    body = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            ShortcutGroup.entries.forEach { group ->
                Text(stringResource(group.title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Shortcut.entries.filter { it.group == group }.forEach { s ->
                    ShortcutLine(keymap.keys(s).joinToString(", ") { it.text() }.ifEmpty { stringResource(CoreRes.string.shortcuts_none) }, stringResource(s.label))
                }
                FixedShortcut.entries.filter { it.group == group }.forEach { ShortcutLine(it.text(), stringResource(it.label)) }
            }
        }
    },
)

@Composable
private fun ShortcutLine(keys: String, label: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
    Text(keys, Modifier.width(170.dp), style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
    Text(label, style = MaterialTheme.typography.bodyMedium)
}
