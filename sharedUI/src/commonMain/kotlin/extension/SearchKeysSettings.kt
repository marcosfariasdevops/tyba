package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SEARCH_TRIGGERS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.normalizeSearchKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.searchKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_meta
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_search_key_reset
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_duplicate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_search_key
import org.jetbrains.compose.resources.stringResource

/**
 * The search trigger on the Extensions page, with what a search key is; each key is edited on its extension's page ([SearchKeyRows]). [sources] are
 * the Browse sources, [keys] come from `SearchKeysUseCase.keys`, and [onSetTrigger] stores the trigger picked.
 */
@Composable
internal fun SearchKeysSection(shown: SettingsSection?, sources: List<BrowseSource>?, keys: SearchKeys, onSetTrigger: (String) -> Unit) {
    val searchable = sources.orEmpty().filter { Capability.SEARCH in it.capabilities }
    val texts = LocalExtensionTexts.current
    val effective = searchKeys(searchable.associate { it.key to texts.of(it.extensionId, it.name) }, keys.overrides)
    Section(SettingsSection.SEARCH_KEYS, shown) {
        ChoiceRow(Setting.searchKeysTrigger, SEARCH_TRIGGERS.map { it to it }, keys.trigger, onPick = onSetTrigger)
        searchable.firstOrNull()?.let { SettingNote(stringResource(Res.string.search_keys_hint, "${keys.trigger}${effective.getValue(it.key)} gta")) }
    }
}

/** One tile per searchable source of [extensionId], showing its key from [keys]; a tap edits it in a dialog, whose Save hands the source key and the key typed to [onSetKey]. */
@Composable
internal fun SearchKeyRows(extensionId: String, sources: List<BrowseSource>?, keys: SearchKeys, onSetKey: (sourceKey: String, key: String) -> Unit) {
    val searchable = sources.orEmpty().filter { Capability.SEARCH in it.capabilities }
    val mine = searchable.filter { it.extensionId == extensionId }
    if (mine.isEmpty()) return
    val overrides = keys.overrides
    val texts = LocalExtensionTexts.current
    val sourceNames = searchable.associate { it.key to texts.of(it.extensionId, it.name) }
    val defaults = searchKeys(sourceNames, emptyMap())
    val effective = searchKeys(sourceNames, overrides)
    var editing by remember { mutableStateOf<BrowseSource?>(null) }
    val label = stringResource(CoreRes.string.ext_search_key)
    mine.forEach { s ->
        val title = if (mine.size > 1) stringResource(Res.string.ext_meta, label, sourceNames.getValue(s.key)) else label
        SettingRow(title, "${keys.trigger}${effective.getValue(s.key)}", onClick = { editing = s }, modifier = Modifier.testTag("search-key-${s.key}")) { OpensIcon() }
    }
    editing?.let { s ->
        val title = if (mine.size > 1) stringResource(Res.string.ext_meta, label, sourceNames.getValue(s.key)) else label
        var draft by remember(s.key) { mutableStateOf(overrides[s.key].orEmpty()) }
        // why: the first source in order keeps a shared key, so the one being typed is flagged when another source already has it
        val clash = searchKeys(sourceNames, if (draft.isEmpty()) overrides - s.key else overrides + (s.key to draft)).let { now -> now.entries.firstOrNull { it.key != s.key && it.value == now.getValue(s.key) }?.key }
        val save = {
            onSetKey(s.key, draft)
            editing = null
        }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(title) },
            text = {
                Column {
                    Text(stringResource(Res.string.search_keys_hint, "${keys.trigger}${defaults.getValue(s.key)} gta"), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = normalizeSearchKey(it) },
                        modifier = Modifier.padding(top = Spacing.md),
                        singleLine = true,
                        placeholder = { Text(defaults.getValue(s.key)) },
                        isError = clash != null,
                        supportingText = clash?.let { c -> { Text(stringResource(Res.string.search_keys_duplicate, sourceNames.getValue(c))) } },
                    )
                    TextButton({ draft = "" }, Modifier.padding(top = Spacing.xs)) { Text(stringResource(Res.string.ext_search_key_reset)) }
                }
            },
            confirmButton = { TextButton(save) { Text(stringResource(CoreRes.string.common_save)) } },
            dismissButton = { TextButton({ editing = null }) { Text(stringResource(CoreRes.string.common_cancel)) } },
        )
    }
}
