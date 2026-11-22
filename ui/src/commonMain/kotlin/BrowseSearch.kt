package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AppBarWithSearch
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Browse's search as Material's search bar: collapsed in the top app bar, and expanded as a full-screen search view on a compact
 * window or as a docked dropdown under the bar from medium width up. The expanded view holds the past searches, the sources'
 * suggestions and the source chips; a submitted search collapses it and its results fill the screen below.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowseSearchBar(
    session: BrowseSession,
    ss: SearchSources,
    state: SearchBarState,
    onQuery: (String) -> Unit,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val fullScreen = !LocalShell.current.window.atLeastMedium
    val expanded = state.targetValue == SearchBarValue.Expanded
    val keys = ss.sources.map { it.key }
    val hint = stringResource(Res.string.browse_hint_all)
    val collapse: () -> Unit = { scope.launch { state.animateToCollapsed() } }
    val submit: (String) -> Unit = { onSubmit(it); collapse() }
    val expand: () -> Unit = { scope.launch { state.animateToExpanded() } }
    // why: opening offers past searches and suggestions for the text; closing without a search puts the field back to the results on screen
    LaunchedEffect(expanded) {
        if (expanded) session.offer(keys)
        else {
            session.closeSuggestions()
            if (session.query != session.submitted) session.query = session.submitted
        }
    }
    val inputField: @Composable () -> Unit = {
        SearchBarDefaults.InputField(
            query = session.query,
            onQueryChange = onQuery,
            onSearch = { if (it.isNotBlank()) submit(it.trim()) },
            expanded = expanded,
            onExpandedChange = { if (it) expand() else collapse() },
            modifier = Modifier.onPreviewKeyEvent { e ->
                val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                if (escape) collapse()
                escape || session.suggestionKey(e, submit)
            },
            placeholder = { Text(hint) },
            leadingIcon = {
                // why: Material puts the way out of a full-screen search view where the leading icon is
                if (fullScreen && expanded) IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.search_close), collapse)
                else SearchScopeLead(session.sources, ss.sources, ss.icons, ss.names, session.query.isNotEmpty(), expand) {
                    Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            trailingIcon = if (session.query.isEmpty()) null else ({
                IconAction(Icons.Default.Clear, stringResource(Res.string.search_clear), { session.clear(keepOffers = expanded) }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }),
        )
    }
    val panel: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = { SearchScopePanel(session, ss, submit) }
    AppBarWithSearch(
        state = state,
        inputField = inputField,
        modifier = modifier,
        actions = actions,
        contentPadding = PaddingValues(horizontal = LocalShell.current.window.windowMargin),
    )
    if (fullScreen) ExpandedFullScreenSearchBar(state = state, inputField = inputField, content = panel)
    else ExpandedDockedSearchBar(state = state, inputField = inputField, content = panel)
}
