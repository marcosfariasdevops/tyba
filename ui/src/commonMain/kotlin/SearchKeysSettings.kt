package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.core.extension.pngDataUriBytes
import io.gitlab.marcosfariasdev.tyba.core.library.DEFAULT_SEARCH_TRIGGER
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.SEARCH_TRIGGERS
import io.gitlab.marcosfariasdev.tyba.core.library.normalizeSearchKey
import io.gitlab.marcosfariasdev.tyba.core.library.searchKeyOverrides
import io.gitlab.marcosfariasdev.tyba.core.library.searchKeys
import io.gitlab.marcosfariasdev.tyba.core.library.searchTrigger
import io.gitlab.marcosfariasdev.tyba.core.library.setSearchKey
import io.gitlab.marcosfariasdev.tyba.core.library.setSearchTrigger
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** [sources] is a parameter so a test can pass them without installing extensions. */
@Composable
internal fun SearchKeysSection(library: Library, shown: SettingsSection?, sources: List<BrowseSource>? = rememberBrowseSources(library)) {
    val searchable = sources.orEmpty().filter { Capability.SEARCH in it.capabilities }
    if (searchable.size < 2) return // with one source keys do nothing
    val scope = rememberCoroutineScope()
    val trigger = remember(library) { library.searchTrigger() }.collectAsState(DEFAULT_SEARCH_TRIGGER).value
    val overrides = remember(library) { library.searchKeyOverrides() }.collectAsState(emptyMap()).value
    val texts = LocalExtensionTexts.current
    val names = searchable.associate { it.key to texts.of(it.extensionId, it.name) }
    val defaults = searchKeys(names, emptyMap())
    val effective = searchKeys(names, overrides)
    Section(SettingsSection.SEARCH_KEYS, shown) {
        SettingNote(stringResource(Res.string.search_keys_hint, "$trigger${effective.getValue(searchable.first().key)} gta"))
        ChoiceRow(stringResource(Res.string.search_keys_trigger), options = SEARCH_TRIGGERS.map { it to it }, selected = trigger) { scope.launch { library.setSearchTrigger(it) } }
        searchable.forEach { s ->
            val name = names.getValue(s.key)
            val mine = effective.getValue(s.key)
            // the first source in order keeps a shared key, so only the later one is flagged
            val clash = effective.entries.firstOrNull { it.key != s.key && it.value == mine }?.key
            SettingRow(name, leading = { ExtensionIcon(name, pngDataUriBytes(s.icon)) }, modifier = Modifier.testTag("search-key-${s.key}")) {
                OutlinedTextField(
                    value = overrides[s.key].orEmpty(),
                    onValueChange = { v -> scope.launch { library.setSearchKey(s.key, normalizeSearchKey(v)) } },
                    modifier = Modifier.width(140.dp),
                    singleLine = true,
                    placeholder = { Text(defaults.getValue(s.key)) },
                    isError = clash != null,
                    supportingText = clash?.let { c -> { Text(stringResource(Res.string.search_keys_duplicate, names.getValue(c))) } },
                )
            }
        }
    }
}
