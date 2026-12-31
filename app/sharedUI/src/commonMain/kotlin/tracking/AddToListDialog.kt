package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_add_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_create
import org.jetbrains.compose.resources.stringResource

/** The icon of "Add to list" in a work's menu. */
internal val AddToListIcon: ImageVector get() = Icons.AutoMirrored.Outlined.PlaylistAdd

/** Ticks the [lists] made by hand that a work is in, those named in [held]; each tick is stored at once, and a new list typed at the bottom is made with the work in it. */
@Composable
internal fun AddToListDialog(lists: List<WorkList>, held: Set<String>, onSet: (String, Boolean) -> Unit, onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val picks = lists.filter { it.kind == WorkListKind.HAND }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("add-to-list"),
        title = { Text(stringResource(Res.string.lists_add)) },
        text = {
            Column {
                if (picks.isEmpty()) Text(stringResource(Res.string.lists_add_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                // why: the lists scroll and the field under them stays in reach
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    picks.forEach { list ->
                        val on = list.key in held
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox) { onSet(list.key, it) }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, null)
                            Text(list.name, Modifier.padding(start = Spacing.md), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    VoiceTextField(name, { name = it }, Modifier.weight(1f), fieldModifier = Modifier.testTag("add-to-list-name"), label = { Text(stringResource(Res.string.lists_new)) }, singleLine = true)
                    IconAction(Icons.Default.Add, stringResource(CoreRes.string.playlists_create), {
                        onCreate(name.trim())
                        name = ""
                    }, enabled = name.isNotBlank())
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(CoreRes.string.common_done), Icons.Default.Check, onDismiss) },
    )
}
