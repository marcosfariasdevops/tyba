package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DockedSearchView
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OfferIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OfferRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QueryField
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
    val opening = rememberOpening(expanded, expand)
    // why: the bar and the open view are two text fields, so the text and its cursor live in one state, or typing that opens the view would go on at the start
    val text = rememberQueryState({ session.query }) {
        if (!expanded && it.isNotEmpty()) expand()
        onQuery(it)
    }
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
        QueryField(
            state = text,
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
            // why: Material asks to open on any focus, also one the system hands to the page's first field, so only [opening] and typing do
            onExpandedChange = { if (!it) collapse() },
            interactionSource = opening.interactions,
            modifier = opening.modifier(expanded).onPreviewKeyEvent { e ->
                val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                if (escape) collapse()
                val down = e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown && !expanded
                if (down) expand()
                escape || down || session.offerKey(e, rows.size) { rows[it]() }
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
    var barWidth by remember { mutableIntStateOf(0) }
    SearchTopBar(state, inputField, chrome, onBack = onBack, scroll = null, actions = actions, modifier = modifier, onFieldWidth = { barWidth = it })
    if (fullScreen) {
        ExpandedFullScreenSearchBar(state = state, inputField = inputField, content = panel)
    } else {
        DockedSearchView(state, inputField, barWidth, panel)
    }
}

/**
 * The field's text as Material keeps it: what the user types goes to [onTyped], and [query] is written into it only where the app changed it
 * on its own, or made something else of the typed text. Its own echo is never written back, which would undo a key typed since.
 */
@Composable
private fun rememberQueryState(query: () -> String, onTyped: (String) -> Unit): TextFieldState {
    val state = remember { TextFieldState(query()) }
    val read by rememberUpdatedState(query)
    val typed by rememberUpdatedState(onTyped)
    LaunchedEffect(state) {
        // why: the query both sides last agreed on; only a value other than it is news
        var known = state.text.toString()
        launch {
            snapshotFlow { read() }.collect {
                if (it != known) {
                    known = it
                    state.setTextAndPlaceCursorAtEnd(it)
                }
            }
        }
        snapshotFlow { state.text.toString() }.collect { text ->
            if (text == known) return@collect
            typed(text)
            known = read()
            if (known != text && state.text.toString() == text) state.setTextAndPlaceCursorAtEnd(known)
        }
    }
    return state
}

/** How a press opens the search: the field's [interactions] and the [modifier] that keeps it from taking a focus nobody asked for. */
private class Opening(val interactions: MutableInteractionSource, val modifier: (expanded: Boolean) -> Modifier)

/**
 * In touch mode the field takes focus, and with it the keyboard, only once it is pressed or the search is [expanded]; a press and release,
 * or a screen reader's click, opens the search with [expand]. From a keyboard it stays focusable, so Tab reaches it.
 */
@Composable
private fun rememberOpening(expanded: Boolean, expand: () -> Unit): Opening {
    val interactions = remember { MutableInteractionSource() }
    var pressed by remember { mutableStateOf(false) }
    val open by rememberUpdatedState(expand)
    val touch = LocalInputModeManager.current.inputMode == InputMode.Touch
    LaunchedEffect(interactions) {
        interactions.interactions.collect {
            if (it is PressInteraction.Release) open()
            // why: a press that became a scroll asked for nothing
            if (it is PressInteraction.Cancel) pressed = false
        }
    }
    SideEffect(expanded) { if (expanded) pressed = false }
    return Opening(interactions) { openNow ->
        // why: a screen reader's click opens the closed bar; in the open view it stays the field's own
        val click = if (openNow) {
            Modifier
        } else {
            Modifier.semantics {
                onClick {
                    open()
                    true
                }
            }
        }
        Modifier
            .pointerInput(Unit) {
                // why: the initial pass, so the field may take focus by the time it sees the same press
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    pressed = true
                }
            }
            .focusProperties { canFocus = !touch || openNow || pressed }
            .then(click)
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
