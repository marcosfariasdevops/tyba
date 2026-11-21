package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.core.library.SearchSuggestions
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.gitlab.marcosfariasdev.tyba.core.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.core.library.searchKeyOverrides
import io.gitlab.marcosfariasdev.tyba.core.library.searchKeysWithFeed
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** The sources a search runs on; [picked] empty = all. Shared by the header field, the phone field and Explore. */
internal class SearchScope {
    var picked by mutableStateOf<Set<String>>(emptySet())
    var panelOpen by mutableStateOf(false)

    /** From All a click picks just that source; picking every source collapses back to All (empty). */
    fun toggle(key: String, all: List<String>) {
        val next = if (picked.isEmpty()) setOf(key) else if (key in picked) picked - key else picked + key
        picked = if (next.size >= all.size) emptySet() else next
    }

    fun effective(all: List<String>): List<String> = all.filter { it in picked }.ifEmpty { all }
}

/** What the search fields need about the searchable sources; [keys] maps source key -> search key. */
internal class SearchSources(
    val sources: List<BrowseSource>, val icons: Map<String, ByteArray>, val names: Map<String, String>,
    val trigger: String, val keys: Map<String, String>,
)

@Composable
internal fun rememberSearchSources(library: Library): SearchSources {
    val searchable = rememberBrowseSources(library).orEmpty().filter { Capability.SEARCH in it.capabilities }
    val icons = rememberSourceIcons(library)
    val texts = LocalExtensionTexts.current
    val trigger = rememberPref(library, SearchTriggerPref).value
    val overrides = remember(library) { library.searchKeyOverrides() }.collectAsState(emptyMap()).value
    val names = searchable.associate { it.key to texts.of(it.extensionId, it.name) }
    return SearchSources(searchable, icons, names, trigger, searchKeysWithFeed(names, overrides))
}

@Composable
internal fun SearchScopeLead(scope: SearchScope, sources: List<BrowseSource>, icons: Map<String, ByteArray>, names: Map<String, String>, typing: Boolean, fallback: @Composable () -> Unit) {
    if (sources.size < 2) return fallback()
    Box(
        Modifier.clip(CircleShape).clickable(onClickLabel = stringResource(Res.string.search_scope_pick), role = Role.Button) { scope.panelOpen = true }.padding(4.dp),
        Alignment.Center,
    ) {
        if (!typing && scope.picked.isEmpty()) fallback()
        else AvatarStack(scope.effective(sources.map { it.key }).map { k -> names[k].orEmpty() to icons[k] }, 24.dp)
    }
}

@Composable
private fun AvatarStack(items: List<Pair<String, ByteArray?>>, size: Dp) {
    val bg = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(horizontalArrangement = Arrangement.spacedBy(-(size / 3)), verticalAlignment = Alignment.CenterVertically) {
        items.take(4).forEach { (name, icon) -> Box(Modifier.background(bg, CircleShape).padding(1.dp)) { ExtensionIcon(name, icon, size) } }
    }
}

/** The popup under a search field: past searches and the sources' suggestions, then the source chips. */
@Composable
internal fun SearchScopePanel(browse: BrowseSession, ss: SearchSources, field: IntRect?, onPick: (String) -> Unit) {
    val offered by browse.suggestions.state.collectAsState()
    SearchScopePanel(browse.sources, ss.sources, ss.icons, ss.names, field, browse.query, ss.trigger, ss.keys, offered, browse.highlighted, onPick, browse::forget)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SearchScopePanel(
    scope: SearchScope, sources: List<BrowseSource>, icons: Map<String, ByteArray>, names: Map<String, String>,
    field: IntRect?, query: String, trigger: String, keys: Map<String, String>,
    offered: SearchSuggestions = SearchSuggestions(), highlighted: Int = -1, onPick: (String) -> Unit = {}, onForget: (String) -> Unit = {},
) {
    val chips = sources.size >= 2
    if (!scope.panelOpen || field == null || (!chips && offered.isEmpty)) return
    val focus = LocalFocusManager.current
    val gap = with(LocalDensity.current) { 4.dp.roundToPx() }
    val provider = remember(field, gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset(field.left.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)), field.bottom + gap)
        }
    }
    val hints = query.startsWith(trigger)
    val all = sources.map { it.key }
    Popup(provider, onDismissRequest = { scope.panelOpen = false; focus.clearFocus() }, properties = PopupProperties(focusable = false, dismissOnClickOutside = true)) {
        val shape = MaterialTheme.shapes.large
        Surface(Modifier.width(with(LocalDensity.current) { field.width.toDp() }).shadow(8.dp, shape), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Column(Modifier.padding(vertical = Spacing.sm)) {
                offered.history.forEachIndexed { i, q -> SuggestionRow(q, past = true, highlighted == i, onPick, onForget) }
                offered.sources.forEachIndexed { i, q -> SuggestionRow(q, past = false, highlighted == offered.history.size + i, onPick, onForget) }
                if (chips) FlowRow(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FilterChip(scope.picked.isEmpty(), { scope.picked = emptySet() }, { Text(stringResource(Res.string.search_scope_all)) })
                    sources.forEach { s ->
                        val name = names[s.key].orEmpty()
                        val label = if (hints) stringResource(Res.string.search_scope_key_chip, name, trigger + keys[s.key].orEmpty()) else name
                        FilterChip(s.key in scope.picked, { scope.toggle(s.key, all) }, { Text(label) }, leadingIcon = { ExtensionIcon(name, icons[s.key], FilterChipDefaults.IconSize) })
                    }
                }
            }
        }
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

internal fun Modifier.trackBounds(onBounds: (IntRect) -> Unit) = onGloballyPositioned { c ->
    val r = c.boundsInWindow()
    onBounds(IntRect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()))
}
