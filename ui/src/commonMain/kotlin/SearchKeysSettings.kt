package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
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
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.core.library.searchKeyPref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.SEARCH_TRIGGERS
import io.gitlab.marcosfariasdev.tyba.core.library.normalizeSearchKey
import io.gitlab.marcosfariasdev.tyba.core.library.searchKeyOverrides
import io.gitlab.marcosfariasdev.tyba.core.library.FEED_SEARCH_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.searchKeysWithFeed
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** [sources] is a parameter so a test can pass them without installing extensions. */
@Composable
internal fun SearchKeysSection(library: Library, shown: SettingsSection?, sources: List<BrowseSource>? = rememberBrowseSources(library)) {
    val searchable = sources.orEmpty().filter { Capability.SEARCH in it.capabilities }
    val scope = rememberCoroutineScope()
    val trigger = rememberPref(library, SearchTriggerPref)
    val overrides = remember(library) { library.searchKeyOverrides() }.collectAsState(emptyMap()).value
    val texts = LocalExtensionTexts.current
    val sourceNames = searchable.associate { it.key to texts.of(it.extensionId, it.name) }
    val feedName = stringResource(Res.string.search_keys_feed)
    val names = mapOf(FEED_SEARCH_SOURCE to feedName) + sourceNames
    val defaults = searchKeysWithFeed(sourceNames, emptyMap())
    val effective = searchKeysWithFeed(sourceNames, overrides)
    Section(SettingsSection.SEARCH_KEYS, shown) {
        SettingNote(stringResource(Res.string.search_keys_hint, "${trigger.value}${effective.getValue(searchable.firstOrNull()?.key ?: FEED_SEARCH_SOURCE)} gta"))
        ChoiceRow(stringResource(Res.string.search_keys_trigger), options = SEARCH_TRIGGERS.map { it to it }, selected = trigger.value) { trigger.set(it) }
        (listOf<BrowseSource?>(null) + searchable).forEach { s ->
            val id = s?.key ?: FEED_SEARCH_SOURCE
            val name = names.getValue(id)
            val mine = effective.getValue(id)
            // the first source in order keeps a shared key, so only the later one is flagged
            val clash = effective.entries.firstOrNull { it.key != id && it.value == mine }?.key
            SettingRow(name, leading = { if (s != null) ExtensionIcon(name, pngDataUriBytes(s.icon)) else Icon(Icons.Default.Search, null) }, modifier = Modifier.testTag("search-key-$id")) {
                OutlinedTextField(
                    value = overrides[id].orEmpty(),
                    onValueChange = { v -> scope.launch { library.set(searchKeyPref(id), normalizeSearchKey(v)) } },
                    modifier = Modifier.width(140.dp),
                    singleLine = true,
                    placeholder = { Text(defaults.getValue(id)) },
                    isError = clash != null,
                    supportingText = clash?.let { c -> { Text(stringResource(Res.string.search_keys_duplicate, names.getValue(c))) } },
                )
            }
        }
    }
}
