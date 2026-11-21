package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.groups
import io.gitlab.marcosfariasdev.tyba.core.library.includes
import io.gitlab.marcosfariasdev.tyba.core.library.matchesByName
import io.gitlab.marcosfariasdev.tyba.core.library.matchesName
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SubscribeDialog(library: Library, source: String, creator: CreatorRef, onDismiss: () -> Unit, onSubscribed: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val groups by remember(library) { library.groups() }.collectAsState(emptyList())
    var ticked by remember { mutableStateOf(emptySet<Long>()) }
    val pending = remember { mutableStateListOf<String>() }
    var name by remember { mutableStateOf("") }
    val trimmed = name.trim()
    val taken = trimmed.isNotEmpty() && (groups.map { it.name } + pending).any { it.equals(trimmed, ignoreCase = true) }
    val canAdd = trimmed.isNotEmpty() && !taken
    fun add() { if (canAdd) { pending += trimmed; name = "" } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.subscribe_title, creator.name), Modifier.semantics { heading() }) },
        text = {
            Column {
                Text(stringResource(Res.string.subscribe_groups), style = MaterialTheme.typography.labelLarge)
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    if (groups.isEmpty() && pending.isEmpty()) Text(
                        stringResource(Res.string.subscribe_no_groups), Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    groups.forEach { g ->
                        val byRule = g.allChannels || g.matchesByName
                        val on = when {
                            g.matchesByName -> g.includes(source, g.matchesName(creator.name))
                            else -> g.allChannels || g.id in ticked
                        }
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, !byRule, Role.Checkbox) { ticked = if (on) ticked - g.id else ticked + g.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(on, null, enabled = !byRule)
                            Column(Modifier.padding(start = Spacing.md)) {
                                Text(g.name)
                                val rule = when {
                                    g.allChannels -> stringResource(Res.string.groups_all_channels)
                                    g.matchesByName -> stringResource(Res.string.groups_name_match_summary, g.nameTerms.joinToString())
                                    else -> null
                                }
                                if (rule != null) Text(rule, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    pending.toList().forEach { p ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(true, role = Role.Checkbox) { pending -= p }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(true, null)
                            Text(p, Modifier.padding(start = Spacing.md))
                        }
                    }
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        name, { name = it }, Modifier.weight(1f),
                        placeholder = { Text(stringResource(Res.string.subscribe_new_group)) },
                        singleLine = true, isError = taken,
                        supportingText = if (taken) ({ Text(stringResource(Res.string.subscribe_name_taken)) }) else null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { add() }),
                    )
                    TextButton(::add, enabled = canAdd) { Text(stringResource(Res.string.subscribe_add)) }
                }
            }
        },
        confirmButton = {
            ConfirmButton(stringResource(Res.string.subscribe_confirm), Icons.Default.Check, {
                scope.launch { library.subscriptions.subscribe(source, creator, ticked, pending.toList()); onSubscribed(); onDismiss() }
            })
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.subscribe_cancel)) } },
    )
}
