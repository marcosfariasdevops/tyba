package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.GroupSizeRange
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_group_custom
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_group_custom_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_group_custom_label
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_group_custom_value
import org.jetbrains.compose.resources.stringResource

// why: ADR 0019, presets cover the usual season and volume lengths; Custom keeps any size from 5 to 100

/** [text] as a group size, or null when it is not a whole number in [GroupSizeRange]. */
fun groupSizeOf(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in GroupSizeRange }

/** The number when [value] is one of [presets], else "Custom: n". */
@Composable
fun groupSizeLabel(value: Int, presets: List<Int>): String = if (value in presets) value.toString() else stringResource(CoreRes.string.series_group_custom_value, value)

/** The field of a custom group size; it shows an error while [text] is not blank and not a size in [GroupSizeRange]. */
@Composable
fun CustomGroupSizeField(text: String, onText: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = text,
        onValueChange = onText,
        modifier = modifier.fillMaxWidth().testTag("group-size-custom"),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        label = { Text(stringResource(CoreRes.string.series_group_custom_label)) },
        supportingText = { Text(stringResource(CoreRes.string.series_group_custom_hint)) },
        isError = text.isNotBlank() && groupSizeOf(text) == null,
    )
}

/** The row of a group-size [setting] (a pref of Int): the current size as its status, the dialog of [presets] and Custom on click. */
@Composable
fun GroupSizeRow(setting: Setting, prefs: PrefStore, presets: List<Int>) {
    val pref = rememberPref(prefs, setting.prefOf<Int>())
    var open by remember { mutableStateOf(false) }
    SettingRow(setting, hint = groupSizeLabel(pref.value, presets), onClick = { open = true }) { OpensIcon() }
    if (open) GroupSizeDialog(stringResource(setting.title), presets, pref.value, pref::set, { open = false }, setting.hint?.let { stringResource(it) })
}

/** Radio choice among [presets] and Custom (5..100); a preset applies at once, Custom with Save. */
@Composable
fun GroupSizeDialog(title: String, presets: List<Int>, value: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit, hint: String? = null) {
    var custom by remember { mutableStateOf(value !in presets) }
    var text by remember { mutableStateOf(if (value in presets) "" else value.toString()) }
    val size = groupSizeOf(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, Modifier.semantics { heading() }) },
        text = {
            Column {
                if (hint != null) Text(hint, Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.selectableGroup()) {
                    presets.forEach { n ->
                        GroupSizeOption(n.toString(), !custom && n == value, Modifier.testTag("group-size-$n")) {
                            onPick(n)
                            onDismiss()
                        }
                    }
                    GroupSizeOption(stringResource(CoreRes.string.series_group_custom), custom, Modifier.testTag("group-size-custom-option")) { custom = true }
                }
                if (custom) CustomGroupSizeField(text, { text = it }, Modifier.padding(top = Spacing.sm))
            }
        },
        confirmButton = {
            if (custom) {
                TextButton({
                    size?.let(onPick)
                    onDismiss()
                }, enabled = size != null) { Text(stringResource(CoreRes.string.common_save)) }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

/** One choice of a dialog about groups: [label] over what it does ([supporting]), if that needs saying. */
@Composable
fun GroupSizeOption(label: String, selected: Boolean, modifier: Modifier = Modifier, supporting: String? = null, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = supporting?.let { { Text(it) } },
        modifier = modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).selectable(selected, role = Role.RadioButton, onClick = onClick),
        leadingContent = { RadioButton(selected, null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
