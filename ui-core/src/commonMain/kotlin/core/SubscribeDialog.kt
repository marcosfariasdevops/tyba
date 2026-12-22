package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.ChannelFacts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_all_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_reason_added
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_reason_matched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_follow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_follow_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_add
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_confirm
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_groups
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_name_taken
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_new_group
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_no_groups
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The Subscribe dialog over [model], the user's groups (null while they load): [onConfirm] gets the ticked group ids and the new group names, then the
 * dialog closes. [series] words it for following a series (ADR 0019), and [masked] leaves out whom it is about, over a page the content gate blurs.
 */
@Composable
fun SubscribeDialog(
    model: GroupedSubscriptions?,
    source: String,
    creator: CreatorRef,
    onDismiss: () -> Unit,
    series: Boolean = false,
    masked: Boolean = false,
    onConfirm: suspend (Set<Long>, List<String>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val groups = model?.userGroups.orEmpty()
    fun matches(g: Group) = model?.ruleTakesNew(g, source, ChannelFacts(listOf(creator.name))) == true
    // why: null until the groups load, then the groups whose rule takes the channel start ticked, less the ones it leaves out (docs/library.md); unticking one bans it (docs/library.md)
    var picked by remember { mutableStateOf<Set<Long>?>(null) }
    if (picked == null && groups.isNotEmpty()) picked = groups.filter { !it.allChannels && matches(it) }.map { it.id }.toSet()
    val ticked = picked.orEmpty()
    val pending = remember { mutableStateListOf<String>() }
    var name by remember { mutableStateOf("") }
    val trimmed = name.trim()
    val taken = trimmed.isNotEmpty() && (groups.map { it.name } + pending).any { it.equals(trimmed, ignoreCase = true) }
    val canAdd = trimmed.isNotEmpty() && !taken
    fun add() {
        if (canAdd) {
            pending += trimmed
            name = ""
        }
    }
    AdaptiveDialog(
        stringResource(if (series) CoreRes.string.series_follow_title else CoreRes.string.subscribe_title, if (masked) creator.name.masked() else creator.name),
        onDismiss,
        confirmButton = {
            ConfirmButton(stringResource(if (series) CoreRes.string.series_follow else CoreRes.string.subscribe_confirm), Icons.Default.Check, {
                scope.launch {
                    onConfirm(ticked, pending.toList())
                    onDismiss()
                }
            })
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.subscribe_cancel)) } },
        tag = "subscribe-dialog",
        header = { Text(stringResource(CoreRes.string.subscribe_groups), style = MaterialTheme.typography.labelLarge) },
    ) {
        Column {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (groups.isEmpty() && pending.isEmpty()) {
                    Text(
                        stringResource(CoreRes.string.subscribe_no_groups),
                        Modifier.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                groups.forEach { g ->
                    GroupTickRow(g, g.allChannels || g.id in ticked, matches(g)) { picked = if (it) ticked + g.id else ticked - g.id }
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
                    placeholder = { Text(stringResource(CoreRes.string.subscribe_new_group)) },
                    singleLine = true, isError = taken,
                    supportingText = if (taken) ({ Text(stringResource(CoreRes.string.subscribe_name_taken)) }) else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                )
                TextButton(::add, enabled = canAdd) { Text(stringResource(CoreRes.string.subscribe_add)) }
            }
        }
    }
}

/**
 * A group in a Groups dialog (docs/library.md): ticking adds the channel or lifts its ban, unticking drops the add or bans a match.
 * The second line says why it is in ([matched] by the rule, or added); an all-channels group cannot be ticked.
 */
@Composable
fun GroupTickRow(g: Group, on: Boolean, matched: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.testTag("group-tick").fillMaxWidth().heightIn(min = 48.dp).toggleable(on, enabled = !g.allChannels, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(on, null, enabled = !g.allChannels)
        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
            Text(g.name)
            val note = when {
                g.allChannels -> stringResource(CoreRes.string.groups_all_channels)
                on && matched -> stringResource(CoreRes.string.groups_reason_matched)
                on -> stringResource(CoreRes.string.groups_reason_added)
                else -> null
            }
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!g.allChannels && on) ReasonIcons(matched, !matched)
    }
}
