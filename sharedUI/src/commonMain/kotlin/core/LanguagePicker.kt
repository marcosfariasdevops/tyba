package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_order_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_order_down
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_order_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_order_up
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_search_none
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.settingHint
import org.jetbrains.compose.resources.stringResource

// why: a list this short is read at a glance; a longer one gets the search field
private const val SEARCH_AFTER = 12

/**
 * The one language picker, single choice (docs/ui.md): [extras] (Auto, Off, Original, the app's language: value to label) on top, then
 * [languages] with their flag and [label] ("Japanese · 日本語"), the [selected] one first, then [common], then the rest by name, under a search
 * field once the list is long. Built on [AdaptiveDialog]; rows are tagged "[tagPrefix]-<tag>" (lowercase).
 */
@Composable
internal fun LanguagePicker(
    title: String,
    languages: List<String>,
    selected: String,
    onDismiss: () -> Unit,
    extras: List<Pair<String, String>> = emptyList(),
    hint: String? = null,
    common: List<String> = COMMON_LANGUAGES,
    tagPrefix: String = "language",
    label: (String) -> String = ::languageEntryLabel,
    onPick: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val shown = remember(languages, selected, query) { pickerLanguages(languages, listOf(selected), common, query, label) }
    AdaptiveDialog(
        title,
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
        tag = "language-picker",
        header = { PickerHeader(hint, query, languages.size > SEARCH_AFTER) { query = it } },
    ) {
        LazyColumn(Modifier.testTag("language-list").selectableGroup()) {
            if (query.isBlank()) {
                items(extras, key = { "extra/${it.first}" }) { (value, text) ->
                    LanguageEntry(null, text, Modifier.testTag("$tagPrefix-extra-$value").selectable(value == selected, role = Role.RadioButton) { onPick(value) }) {
                        RadioButton(value == selected, null)
                    }
                }
            }
            items(shown, key = { it }) { tag ->
                val on = tag.equals(selected, ignoreCase = true)
                LanguageEntry(tag, label(tag), Modifier.testTag("$tagPrefix-${tag.lowercase()}").selectable(on, role = Role.RadioButton) { onPick(tag) }) { RadioButton(on, null) }
            }
            if (shown.isEmpty()) item(key = "none") { NoMatch(query) }
        }
    }
}

/**
 * The one language picker, multiple choice in priority order (docs/library.md and docs/ui.md): the [picked] ones first, each with a grip to drag and Move up
 * and Move down (buttons and accessibility actions), then the rest of [languages] as in the single choice. Checking one appends it, unchecking
 * removes it, and the last one cannot be unchecked; [onChange] gets the new order. While searching, the order rests and the matches show checked
 * or not. [dismissButton] is an extra action (a work's "Use default").
 */
@Composable
internal fun LanguagePicker(
    title: String,
    languages: List<String>,
    picked: List<String>,
    onDismiss: () -> Unit,
    hint: String? = stringResource(Res.string.lang_order_hint),
    common: List<String> = COMMON_LANGUAGES,
    tagPrefix: String = "language",
    dismissButton: (@Composable () -> Unit)? = null,
    onChange: (List<String>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val all = (picked + languages).distinctBy { it.lowercase() }
    val searching = query.isNotBlank()
    val rest = remember(all, picked, query) { pickerLanguages(all, if (searching) emptyList() else picked, common, query, ::languageEntryLabel).let { if (searching) it else it.drop(picked.size) } }
    fun isPicked(tag: String) = picked.any { it.equals(tag, ignoreCase = true) }
    AdaptiveDialog(
        title,
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.lang_order_close)) } },
        dismissButton = dismissButton,
        tag = "language-picker",
        header = { PickerHeader(hint, query, all.size > SEARCH_AFTER) { query = it } },
    ) {
        LazyColumn(Modifier.testTag("language-list")) {
            if (!searching) item(key = "picked") { Column { PickedLanguages(picked, tagPrefix, onChange) } }
            items(rest, key = { it }) { tag ->
                val on = isPicked(tag)
                val removable = !on || picked.size > 1
                LanguageEntry(
                    tag,
                    languageEntryLabel(tag),
                    Modifier.testTag("$tagPrefix-${tag.lowercase()}").toggleable(on, removable, Role.Checkbox) { onChange(if (on) picked.filterNot { it.equals(tag, ignoreCase = true) } else picked + tag) },
                ) { Checkbox(on, null, enabled = removable) }
            }
            if (searching && rest.isEmpty()) item(key = "none") { NoMatch(query) }
        }
    }
}

@Composable
private fun PickedLanguages(picked: List<String>, tagPrefix: String, onChange: (List<String>) -> Unit) = ReorderableItems(picked, onCommit = onChange) { tag, reorder ->
    val name = languageName(tag)
    val up = stringResource(Res.string.lang_order_up, name)
    val down = stringResource(Res.string.lang_order_down, name)
    val removable = picked.size > 1
    LanguageEntry(
        tag,
        languageEntryLabel(tag),
        Modifier.testTag("$tagPrefix-${tag.lowercase()}").toggleable(true, removable, Role.Checkbox) { onChange(picked - tag) }.semantics {
            // why: dragging is not possible with a screen reader or a keyboard, so the same move is an action of the row
            customActions = listOfNotNull(
                if (reorder.index > 0) CustomAccessibilityAction(up) { reorder.move(-1).let { true } } else null,
                if (reorder.index < reorder.last) CustomAccessibilityAction(down) { reorder.move(1).let { true } } else null,
            )
        },
    ) {
        Checkbox(true, null, enabled = removable)
        DragGrip(reorder)
    }
}

@Composable
private fun ColumnScope.PickerHeader(hint: String?, query: String, search: Boolean, onQuery: (String) -> Unit) {
    if (hint != null) Text(hint, Modifier.padding(bottom = Spacing.md), style = MaterialTheme.typography.bodyMedium)
    if (search) {
        OutlinedTextField(
            query,
            onQuery,
            Modifier.testTag("language-search").fillMaxWidth().padding(bottom = Spacing.sm),
            label = { Text(stringResource(Res.string.lang_search)) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            singleLine = true,
        )
    }
}

@Composable
private fun NoMatch(query: String) = Text(
    stringResource(Res.string.lang_search_none, query.trim()),
    Modifier.padding(vertical = Spacing.md),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** One row of the picker: [tag]'s flag (a language icon for an extra), [text], and the [control] at the end. */
@Composable
private fun LanguageEntry(tag: String?, text: String, modifier: Modifier, control: @Composable () -> Unit) = ListItem(
    headlineContent = { Text(text) },
    modifier = modifier.fillMaxWidth().clip(MaterialTheme.shapes.small),
    leadingContent = { LanguageFlag(tag, height = 16.dp) },
    trailingContent = { Row(verticalAlignment = Alignment.CenterVertically) { control() } },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
)

/** The row of [setting], whose value is one language: it shows the pick and opens [LanguagePicker]; [extras], [common] and [label] as there. */
@Composable
internal fun LanguageRow(
    setting: Setting,
    languages: List<String>,
    selected: String,
    modifier: Modifier = Modifier,
    extras: List<Pair<String, String>> = emptyList(),
    common: List<String> = COMMON_LANGUAGES,
    onPick: (String) -> Unit,
) = LanguageRowWith(stringResource(setting.title), settingHint(setting), languages, selected, extras, common, ::languageEntryLabel, onPick) { status, open ->
    SettingRow(setting, status, modifier, onClick = open)
}

/** A one-language row that is not a setting of its own (a source's titles language); as the other [LanguageRow]. */
@Composable
internal fun LanguageRow(
    title: String,
    hint: String?,
    languages: List<String>,
    selected: String,
    extras: List<Pair<String, String>> = emptyList(),
    label: (String) -> String = ::languageEntryLabel,
    onPick: (String) -> Unit,
) = LanguageRowWith(title, hint, languages, selected, extras, COMMON_LANGUAGES, label, onPick) { status, open -> SettingRow(title, status, onClick = open) }

@Composable
private fun LanguageRowWith(
    title: String,
    hint: String?,
    languages: List<String>,
    selected: String,
    extras: List<Pair<String, String>>,
    common: List<String>,
    label: (String) -> String,
    onPick: (String) -> Unit,
    row: @Composable (status: String, open: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    row(extras.firstOrNull { it.first == selected }?.second ?: label(selected)) { open = true }
    if (open) {
        LanguagePicker(title, languages, selected, { open = false }, extras, hint, common, label = label) {
            open = false
            onPick(it)
        }
    }
}

/** The row of [setting], whose value is languages in priority order: it lists them and opens [LanguagePicker] in multiple choice. */
@Composable
internal fun LanguagesRow(setting: Setting, languages: List<String>, picked: List<String>, modifier: Modifier = Modifier, onChange: (List<String>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(setting, picked.joinToString(", ") { languageName(it) }, modifier, onClick = { open = true })
    if (open) LanguagePicker(stringResource(setting.title), languages, picked, { open = false }, onChange = onChange)
}
