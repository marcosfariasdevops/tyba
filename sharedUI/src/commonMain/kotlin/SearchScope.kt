package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchSuggestions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.SearchField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_history_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_suggestion_search
import org.jetbrains.compose.resources.stringResource

/** What the search fields need about the searchable sources; [keys] maps source key -> search key. */
internal class SearchSources(
    val sources: List<BrowseSource>,
    val icons: Map<String, ByteArray>,
    val names: Map<String, String>,
    val trigger: String,
    val keys: Map<String, String>,
)

/** [rememberSearchSources] over [library]; a screen on a ViewModel takes the form with [InstalledSources] and [SearchKeys]. */
@Composable
internal fun rememberSearchSources(library: Library): SearchSources {
    val trigger = rememberPref(library.prefs, SearchTriggerPref).value
    val overrides = remember(library) { library.browse.searchKeyOverrides() }.collectAsState(emptyMap()).value
    return rememberSearchSources(InstalledSources(browseSources = rememberBrowseSources(library), sourceIcons = rememberSourceIcons(library)), SearchKeys(trigger, overrides))
}

/** What the search fields need, from [sources] (`InstalledSourcesUseCase`) and [keys] (`SearchKeysUseCase`): the searchable sources, named in the app's language. */
@Composable
internal fun rememberSearchSources(sources: InstalledSources, keys: SearchKeys): SearchSources {
    val searchable = sources.browseSources.orEmpty().filter { Capability.SEARCH in it.capabilities }
    val texts = LocalExtensionTexts.current
    val names = searchable.associate { it.key to texts.of(it.extensionId, it.name) }
    return SearchSources(searchable, sources.sourceIcons, names, keys.trigger, searchKeys(names, keys.overrides))
}

/** What the expanded search offers: past searches and the sources' suggestions for the typed text. */
@Composable
internal fun SearchOffers(browse: SearchField, onPick: (String) -> Unit) {
    val offered by browse.suggestions.state.collectAsState()
    SearchOffers(offered, browse.highlighted, onPick, browse::forget)
}

@Composable
internal fun SearchOffers(offered: SearchSuggestions, highlighted: Int = -1, onPick: (String) -> Unit = {}, onForget: (String) -> Unit = {}) {
    // why: the docked dropdown is as tall as its rows, so a long list scrolls instead of growing past the window
    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = Spacing.sm)) {
        offered.history.forEachIndexed { i, q -> SuggestionRow(q, past = true, highlighted == i, onPick, onForget) }
        offered.sources.forEachIndexed { i, q -> SuggestionRow(q, past = false, highlighted == offered.history.size + i, onPick, onForget) }
    }
}

@Composable
private fun SuggestionRow(text: String, past: Boolean, highlighted: Boolean, onPick: (String) -> Unit, onForget: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(if (highlighted) c.secondaryContainer else Color.Transparent)
            .clickable(onClickLabel = stringResource(Res.string.search_suggestion_search)) { onPick(text) }
            .padding(start = Spacing.lg, end = Spacing.sm).heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (past) Icons.Default.History else Icons.Default.Search, null, Modifier.size(20.dp), tint = c.onSurfaceVariant)
        Spacer(Modifier.width(Spacing.md))
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (past) IconAction(Icons.Default.Close, stringResource(Res.string.search_history_remove, text), { onForget(text) }, tint = c.onSurfaceVariant)
    }
}
