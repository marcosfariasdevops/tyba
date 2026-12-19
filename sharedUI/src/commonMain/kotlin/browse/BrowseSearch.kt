package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchHint
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchOffers
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchTopBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.icon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_close
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Browse's search as Material's search bar: collapsed in the top app bar, and expanded as a full-screen search view on a compact
 * window or as a docked dropdown under the bar from medium width up. The expanded view holds the past searches and the sources'
 * suggestions; a submitted search collapses it and its results fill the screen below. [hint] says where it searches ("Search comics"), [scope] is the sources it asks.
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
    modifier: Modifier = Modifier,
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
            onSearch = { if (it.isNotBlank()) submit(it.trim()) },
            expanded = expanded,
            onExpandedChange = { if (it) expand() else collapse() },
            modifier = Modifier.onPreviewKeyEvent { e ->
                val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                if (escape) collapse()
                escape || session.suggestionKey(e, submit)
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
    val panel: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = { SearchOffers(session, submit) }
    val chrome = if (LocalShell.current.rail) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer
    SearchTopBar(state, inputField, chrome, onBack = null, scroll = null, actions = actions, modifier = modifier)
    if (fullScreen) {
        ExpandedFullScreenSearchBar(state = state, inputField = inputField, content = panel)
    } else {
        ExpandedDockedSearchBar(state = state, inputField = inputField, content = panel)
    }
}
