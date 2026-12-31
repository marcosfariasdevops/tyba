package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchSuggestions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.searchKeys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_history_remove
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_suggestion_search
import org.jetbrains.compose.resources.stringResource

/** What the search fields need about the searchable sources; [keys] maps source key -> search key. */
class SearchSources(
    val sources: List<BrowseSource>,
    val icons: Map<String, ByteArray>,
    val names: Map<String, String>,
    val trigger: String,
    val keys: Map<String, String>,
)

/** What the search fields need, from [sources] (`InstalledSourcesUseCase`) and [keys] (`SearchKeysUseCase`): the searchable sources, named in the app's language. */
@Composable
fun rememberSearchSources(sources: InstalledSources, keys: SearchKeys): SearchSources {
    val searchable = sources.browseSources.orEmpty().filter { Capability.SEARCH in it.capabilities }
    val texts = LocalExtensionTexts.current
    val names = searchable.associate { it.key to texts.of(it.extensionId, it.name) }
    return SearchSources(searchable, sources.sourceIcons, names, keys.trigger, searchKeys(names, keys.overrides))
}

/** What the expanded search offers: [leading] first, then past searches and the sources' suggestions for the typed text. [highlighted] is a row of the [offered] ones. */
@Composable
fun SearchOffers(offered: SearchSuggestions, highlighted: Int = -1, onPick: (String) -> Unit = {}, onForget: (String) -> Unit = {}, leading: @Composable ColumnScope.() -> Unit = {}) {
    // why: the docked dropdown is as tall as its rows, so a long list scrolls instead of growing past the window
    Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = Spacing.sm)) {
        leading()
        offered.history.forEachIndexed { i, q -> SuggestionRow(q, past = true, highlighted == i, onPick, onForget) }
        offered.sources.forEachIndexed { i, q -> SuggestionRow(q, past = false, highlighted == offered.history.size + i, onPick, onForget) }
    }
}

@Composable
private fun SuggestionRow(text: String, past: Boolean, highlighted: Boolean, onPick: (String) -> Unit, onForget: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    OfferRow(
        highlighted,
        { onPick(text) },
        clickLabel = stringResource(CoreRes.string.search_suggestion_search),
        icon = { Icon(if (past) Icons.Default.History else Icons.Default.Search, null, Modifier.size(20.dp), tint = c.onSurfaceVariant) },
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (past) IconAction(Icons.Default.Close, stringResource(CoreRes.string.search_history_remove, text), { onForget(text) }, tint = c.onSurfaceVariant)
    }
}

/** One row of the open search: [icon] in the column every row keeps for it, then [content]. The [highlighted] one is what Enter takes, and scrolls into view. */
@Composable
fun OfferRow(highlighted: Boolean, onClick: () -> Unit, minHeight: Dp = Sizes.touchTarget, clickLabel: String? = null, icon: @Composable () -> Unit, content: @Composable RowScope.() -> Unit) {
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(highlighted) { if (highlighted) view.bringIntoView() }
    Row(
        Modifier.bringIntoViewRequester(view).fillMaxWidth().padding(horizontal = Spacing.sm).clip(CircleShape)
            .background(if (highlighted) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClickLabel = clickLabel, onClick = onClick)
            .then(if (highlighted) Modifier.semantics { selected = true } else Modifier)
            .padding(start = Spacing.md).heightIn(min = minHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(OfferIcon), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(Spacing.md))
        content()
    }
}

/** The side of the icon column of an [OfferRow]. */
val OfferIcon = 28.dp
