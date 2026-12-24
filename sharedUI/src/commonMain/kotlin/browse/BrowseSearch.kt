package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExpandedDockedSearchBar
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OfferIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OfferRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchHint
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchOffers
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchTopBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.icon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_go_to_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_go_to_source_key
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_open_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_search_within
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sources_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_suggestion_search
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Browse's search as Material's search bar: collapsed in the top app bar, and expanded as a full-screen search view on a compact
 * window or as a docked dropdown under the bar from medium width up. The expanded view holds the [places] the typed text leads to, then the past searches and
 * the sources' suggestions; a submitted search collapses it and its results fill the screen below. [hint] says where it searches ("Search comics"), [scope] is the sources it asks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowseSearchBar(
    session: SearchField,
    state: SearchBarState,
    hint: String,
    scope: List<String>,
    onQuery: (String) -> Unit,
    onSubmit: (String) -> Unit,
    places: SearchPlaces,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val coroutines = rememberCoroutineScope()
    val fullScreen = !LocalShell.current.window.atLeastMedium
    val expanded = state.targetValue == SearchBarValue.Expanded
    val collapse: () -> Unit = { coroutines.launch { state.animateToCollapsed() } }
    val submit: (String) -> Unit = {
        onSubmit(it)
        collapse()
    }
    // why: the page this one makes way for comes after the search closed, so this one is left with its search closed
    val leave: (() -> Unit) -> Unit = { go ->
        coroutines.launch {
            state.animateToCollapsed()
            go()
        }
    }
    val offered by session.suggestions.state.collectAsStateWithLifecycle()
    val first = places.rows(session.query.trim(), leave)
    val rows = first + (offered.history + offered.sources).map { { submit(it) } }
    val expand: () -> Unit = { coroutines.launch { state.animateToExpanded() } }
    // why: opening offers past searches and suggestions for the text; closing without a search puts the field back to the results on screen
    DisposableEffect(expanded) {
        if (expanded) {
            session.offer(scope)
        } else {
            session.closeSuggestions()
            session.restoreQuery()
        }
        onDispose {}
    }
    val inputField: @Composable () -> Unit = {
        SearchBarDefaults.InputField(
            query = session.query,
            onQueryChange = onQuery,
            // why: the keyboard's search key does what Enter does
            onSearch = {
                val row = rows.getOrNull(session.highlighted)
                if (row != null) {
                    row()
                } else if (it.isNotBlank()) {
                    submit(it.trim())
                }
            },
            expanded = expanded,
            onExpandedChange = { if (it) expand() else collapse() },
            modifier = Modifier.onPreviewKeyEvent { e ->
                val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                if (escape) collapse()
                escape || session.offerKey(e, rows.size) { rows[it]() }
            },
            placeholder = { SearchHint(hint) },
            leadingIcon = {
                // why: Material puts the way out of a full-screen search view where the leading icon is
                if (fullScreen && expanded) {
                    IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.search_close), collapse)
                } else {
                    Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            trailingIcon = if (session.query.isEmpty()) {
                null
            } else {
                (
                    {
                        IconAction(Icons.Default.Clear, stringResource(CoreRes.string.search_clear), { session.clear(keepOffers = expanded) }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    )
            },
        )
    }
    val panel: @Composable ColumnScope.() -> Unit = {
        SearchOffers(offered, session.highlighted - first.size, submit, session::forget) { SearchPlaceRows(places, session.query.trim(), first, session.highlighted, enter = !fullScreen && LocalDesktop.current) }
    }
    val chrome = if (LocalShell.current.rail) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer
    SearchTopBar(state, inputField, chrome, onBack = onBack, scroll = null, actions = actions, modifier = modifier)
    if (fullScreen) {
        ExpandedFullScreenSearchBar(state = state, inputField = inputField, content = panel)
    } else {
        ExpandedDockedSearchBar(state = state, inputField = inputField, content = panel)
    }
}

/** Where the typed text can lead besides a search of the page's own: the sources it may be the name of ([matches]) and the ones it can be searched in ([within]; every source comes before them). */
internal class SearchPlaces(
    val matches: List<SourceRow>,
    val within: List<SourceRow>,
    val icons: Map<String, ByteArray>,
    val onGo: (String) -> Unit,
    /** Searches the text in one source, or in every one with null. */
    val onSearch: (String?, String) -> Unit,
) {
    /** The "Search in" rows, null for every source; none without a choice to make. */
    val targets: List<SourceRow?> get() = if (within.isEmpty()) emptyList() else listOf(null) + within

    /** What each row does for [query], in the order [SearchPlaceRows] draws them; [leave] closes the search first. */
    fun rows(query: String, leave: (() -> Unit) -> Unit): List<() -> Unit> {
        if (query.isEmpty()) return emptyList()
        return matches.map { { leave { onGo(it.key) } } } + targets.map { { leave { onSearch(it?.key, query) } } }
    }
}

/** The first rows of the open search: the sources to go to, then where to search [query]; [actions] is what each does. [highlighted] is the one Enter takes, which says so with [enter] when it goes to a source. */
@Composable
private fun SearchPlaceRows(places: SearchPlaces, query: String, actions: List<() -> Unit>, highlighted: Int, enter: Boolean) {
    if (actions.isEmpty()) return
    if (places.matches.isNotEmpty()) SectionHeader(stringResource(Res.string.browse_go_to_source), inset = Spacing.xl)
    places.matches.forEachIndexed { i, source ->
        OfferRow(highlighted == i, actions[i], 56.dp, stringResource(Res.string.browse_open_source, source.name), icon = { ExtensionIcon(source.name, places.icons[source.key], OfferIcon) }) {
            RowName(source.name)
            if (enter && highlighted == i) Text(stringResource(Res.string.browse_go_to_source_key), Modifier.padding(end = Spacing.lg), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
    val targets = places.targets
    if (targets.isEmpty()) return
    SectionHeader(stringResource(Res.string.browse_search_within, query), inset = Spacing.xl)
    targets.forEachIndexed { n, source ->
        val i = places.matches.size + n
        OfferRow(highlighted == i, actions[i], clickLabel = stringResource(CoreRes.string.search_suggestion_search), icon = { PlaceIcon(source, places.icons) }) {
            RowName(source?.name ?: stringResource(Res.string.browse_sources_all))
        }
    }
}

@Composable
private fun PlaceIcon(source: SourceRow?, icons: Map<String, ByteArray>) {
    if (source == null) {
        Icon(Icons.Default.GridView, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        ExtensionIcon(source.name, icons[source.key], OfferIcon)
    }
}

@Composable
private fun RowScope.RowName(name: String) = Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
