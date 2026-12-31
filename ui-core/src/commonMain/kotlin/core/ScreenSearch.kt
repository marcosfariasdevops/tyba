package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExpandedDockedSearchBar
import androidx.compose.material3.ExpandedFullScreenSearchBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SearchBarScrollBehavior
import androidx.compose.material3.SearchBarState
import androidx.compose.material3.SearchBarValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_close
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The bar a screen draws: a small bar, a bar holding a search, or the flexible bar of a titled detail page. */
enum class BarKind { Small, Search, Medium }

/** The scroll behaviour of one [AppBar]: its [connection] goes on the screen's scrolling content (or its parent) through [barScroll]. */
@OptIn(ExperimentalMaterial3Api::class)
@Stable
class BarScroll(val top: TopAppBarScrollBehavior?, val search: SearchBarScrollBehavior?) {
    val connection: NestedScrollConnection get() = checkNotNull(top?.nestedScrollConnection ?: search?.nestedScrollConnection)

    /** Brings a bar that scrolled away or shrank back whole, as a scroll up to the top does. */
    fun show() {
        // why: a flexible bar takes no part in a scroll up until its content is at the top
        top?.state?.heightOffset = 0f
        search?.nestedScrollConnection?.onPreScroll(Offset(0f, WHOLE_BAR), NestedScrollSource.UserInput)
    }
}

// why: more than any bar is tall; the behaviour stops at the whole bar
private const val WHOLE_BAR = 100_000f

/**
 * Material's behaviour for [kind]: the bar returns on any scroll up; the flexible bar collapses its title until the content is at its top again.
 * With the [place] the bar belongs to, selecting that place again returns the bar whole too, as [ScrollToTopOnReselect] does its list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberBarScroll(kind: BarKind = BarKind.Small, place: PlaceRoot? = null): BarScroll {
    val bar = when (kind) {
        BarKind.Small -> BarScroll(TopAppBarDefaults.enterAlwaysScrollBehavior(), null)
        BarKind.Medium -> BarScroll(TopAppBarDefaults.exitUntilCollapsedScrollBehavior(), null)
        BarKind.Search -> BarScroll(null, SearchBarDefaults.enterAlwaysSearchBarScrollBehavior())
    }
    if (place != null) {
        val reselected = LocalShell.current.nav.reselected
        val now by rememberUpdatedState(bar)
        // why: a list told to go to its top moves without the scroll that a bar follows
        LaunchedEffect(reselected, place) { reselected.collect { if (it == place) now.show() } }
    }
    return bar
}

fun Modifier.barScroll(scroll: BarScroll?): Modifier = if (scroll == null) this else nestedScroll(scroll.connection)

/** A screen's own search: its [query] and the Material [state] of its bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Stable
class BarSearch(val state: SearchBarState, val query: String, private val onQuery: (String) -> Unit, private val scope: CoroutineScope) {
    fun collapse() {
        scope.launch { state.animateToCollapsed() }
    }

    /** Opens the results of [query], as when they were left. */
    fun reopen(query: String) {
        onQuery(query)
        scope.launch { state.animateToExpanded() }
    }

    /** Ends the search: empties the field and puts the bar back. */
    fun close() {
        onQuery("")
        collapse()
    }

    /**
     * The [SearchSpec] for this search, under [hint]; [trailing] sits in the field before its clear button.
     * [results] is the expanded view (full screen on a compact window, a dropdown from medium); a screen that filters its own content leaves it out, and its field then filters in place with no view.
     * With [clearOnCollapse] leaving the view drops the query, for a view whose [results] are the only place the query shows.
     * With a [toggle] the search is an icon of the bar until it opens.
     * [margin] is what the field keeps from the edges of a pane narrower than the window; null is the window's own margin.
     */
    fun spec(
        hint: String,
        trailing: (@Composable () -> Unit)? = null,
        fieldModifier: Modifier = Modifier,
        clearOnCollapse: Boolean = false,
        margin: Dp? = null,
        toggle: SearchToggle? = null,
        results: (@Composable ColumnScope.() -> Unit)? = null,
    ) = SearchSpec(hint, query, onQuery, state, ::collapse, trailing, fieldModifier, clearOnCollapse, margin, toggle, results)
}

/** Whether the search of a bar shows its field (docs/ui.md): it waits behind an icon until a tap opens it in the bar's place, and a query keeps it [open]. */
@Stable
class SearchToggle internal constructor(private val opened: MutableState<Boolean>, private val query: () -> String, private val onEnd: () -> Unit) {
    val open: Boolean get() = opened.value || query().isNotEmpty()

    // why: only a tap on the icon gives the field the focus, never a restored query, and only closing the field gives it back to the icon
    internal var focusField = false
    internal var focusIcon = false

    fun show() {
        focusField = true
        opened.value = true
    }

    /** Ends the search and puts the bar back. */
    fun close() {
        focusIcon = true
        opened.value = false
        onEnd()
    }

    /** Keeps the field open once it holds a query, so emptying it to type another does not close it. */
    internal fun hold() {
        if (query().isNotEmpty()) opened.value = true
    }
}

@Composable
fun rememberSearchToggle(search: BarSearch): SearchToggle {
    val opened = rememberSaveable { mutableStateOf(false) }
    val now by rememberUpdatedState(search)
    // why: [search] is a new object at each composition, and reading the query through it would compose the screen again without end
    val query by rememberUpdatedState(search.query)
    return remember(opened) { SearchToggle(opened, { query }, { now.close() }) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberBarSearch(): BarSearch {
    val state = rememberSearchBarState()
    var query by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    return BarSearch(state, query, { query = it }, scope)
}

/** A search whose [query] a ViewModel keeps (docs/ui.md), changed through [onQuery]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberBarSearch(query: String, onQuery: (String) -> Unit): BarSearch = BarSearch(rememberSearchBarState(), query, onQuery, rememberCoroutineScope())

/** What an [AppBar] needs for its search; see [BarSearch.spec]. */
@OptIn(ExperimentalMaterial3Api::class)
class SearchSpec(
    val hint: String,
    val query: String,
    val onQuery: (String) -> Unit,
    val state: SearchBarState,
    val collapse: () -> Unit,
    val trailing: (@Composable () -> Unit)?,
    val fieldModifier: Modifier,
    val clearOnCollapse: Boolean,
    val margin: Dp?,
    val toggle: SearchToggle?,
    val results: (@Composable ColumnScope.() -> Unit)?,
)

/**
 * A screen's search as Material's search bar (docs/ui.md) in a [SearchTopBar], expanding to a full-screen search view on a
 * compact window and to a docked dropdown from medium. Escape in the field and Back close it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenSearchBar(
    spec: SearchSpec,
    chrome: Color,
    onBack: (() -> Unit)?,
    scroll: SearchBarScrollBehavior?,
    actions: @Composable RowScope.() -> Unit,
) {
    val window = LocalShell.current.window
    val fullScreen = !window.atLeastMedium
    val state = spec.state
    val scope = rememberCoroutineScope()
    // why: a screen that filters its own content shows the list under the field as you type, so it has no view to expand into
    val inline = spec.results == null
    val focus = LocalFocusManager.current
    val toggle = spec.toggle
    val field = remember { FocusRequester() }
    if (toggle != null) {
        BackHandler(onBack = toggle::close)
        SideEffect(spec.query) { toggle.hold() }
        SideEffect(Unit) {
            if (toggle.focusField) field.requestFocus()
            toggle.focusField = false
        }
    }
    val expanded = !inline && state.targetValue == SearchBarValue.Expanded
    var wasExpanded by remember { mutableStateOf(false) }
    // why: a view whose results are the only place the query shows would otherwise leave a filter nobody can see
    DisposableEffect(expanded) {
        if (wasExpanded && !expanded && spec.clearOnCollapse) spec.onQuery("")
        wasExpanded = expanded
        onDispose {}
    }
    // why: the bar and the open view are two text fields, so the text, its cursor and what is spoken into it live in one state
    val text = rememberQueryState({ spec.query }, spec.onQuery)
    val voice = rememberSpokenField(text, floats = !expanded)
    val inputField: @Composable () -> Unit = {
        QueryField(
            state = text,
            onSearch = { if (inline) focus.clearFocus() else spec.collapse() },
            expanded = expanded,
            onExpandedChange = {
                if (!inline) {
                    if (it) scope.launch { state.animateToExpanded() } else spec.collapse()
                }
            },
            modifier = Modifier.then(spec.fieldModifier).focusRequester(field).onPreviewKeyEvent { e ->
                val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                if (escape && toggle != null) {
                    toggle.close()
                } else if (escape && inline) {
                    spec.onQuery("")
                    focus.clearFocus()
                } else if (escape && expanded) {
                    spec.collapse()
                }
                escape && (inline || expanded)
            },
            placeholder = { SearchHint(spec.hint) },
            leadingIcon = {
                // why: Material puts the way out of a full-screen search view where the leading icon is
                if (toggle != null) {
                    IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.search_close), toggle::close)
                } else if (fullScreen && expanded) {
                    IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.search_close), spec.collapse)
                } else {
                    Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            // why: what is said while the view is closed would filter results that nobody sees
            trailingIcon = searchTrailing(voice, LocalVoiceTyping.current != null, spec.query, { spec.onQuery("") }, spec.trailing) { if (!inline && !expanded) scope.launch { state.animateToExpanded() } },
        )
    }
    var barWidth by remember { mutableIntStateOf(0) }
    val panel: @Composable ColumnScope.() -> Unit = {
        SearchVoicePanel(voice)
        spec.results?.invoke(this)
    }
    SearchTopBar(state, inputField, chrome, onBack, scroll, actions, margin = spec.margin ?: window.windowMargin, onFieldWidth = { barWidth = it })
    if (inline) return
    if (fullScreen) {
        ExpandedFullScreenSearchBar(state = state, inputField = inputField, content = panel)
    } else {
        DockedSearchView(state, inputField, barWidth, panel)
    }
}

/** What a search field has at its end: the page's [own] control, the way to clear a [query], and, while voice typing is [offered], the microphone of [voice], whose press also does [onSpeak]; null when there is none of them. */
fun searchTrailing(voice: SpokenField, offered: Boolean, query: String, onClear: () -> Unit, own: (@Composable () -> Unit)? = null, onSpeak: () -> Unit = {}): (@Composable () -> Unit)? {
    if (query.isEmpty() && own == null && !offered) return null
    return {
        Row(verticalAlignment = Alignment.CenterVertically) {
            own?.invoke()
            if (query.isNotEmpty()) IconAction(Icons.Default.Clear, stringResource(CoreRes.string.search_clear), onClear, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            VoiceButton(voice, onPress = onSpeak)
        }
    }
}

/** What voice typing says of an open search view, right under its field: over the page it would be behind the view. */
@Composable
fun SearchVoicePanel(voice: SpokenField) = VoicePanel(voice, Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm))

/** The open search from medium width up: Material's docked dropdown, as wide as the bar it covers ([barWidth], in pixels, 0 until it is measured) rather than Material's 360dp. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DockedSearchView(state: SearchBarState, inputField: @Composable () -> Unit, barWidth: Int, content: @Composable ColumnScope.() -> Unit) {
    val width = if (barWidth == 0) Modifier else with(LocalDensity.current) { Modifier.width(barWidth.toDp()) }
    // why: the dropdown lays its rows out to the field's width, so the width goes on the field
    val field: @Composable () -> Unit = { Box(width, propagateMinConstraints = true) { inputField() } }
    ExpandedDockedSearchBar(state = state, inputField = field, content = content)
}

/** A search field's placeholder: one line, cut short in a narrow bar rather than wrapped. */
@Composable
fun SearchHint(hint: String) = Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis)

/**
 * The top bar of every screen search (docs/ui.md): Material's [SearchBar] starting on the window margin, where the chips and the grid
 * below start, and filling the bar up to Material's 720dp, with [actions] at the end. [AppBarWithSearch] centres a 360dp field between
 * the back arrow and the actions instead, so the field moved from screen to screen with the number of actions. [onFieldWidth] gets the
 * bar's own width in pixels, which [DockedSearchView] takes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchTopBar(
    state: SearchBarState,
    inputField: @Composable () -> Unit,
    chrome: Color,
    onBack: (() -> Unit)?,
    scroll: SearchBarScrollBehavior?,
    actions: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    margin: Dp = LocalShell.current.window.windowMargin,
    onFieldWidth: (Int) -> Unit = {},
) {
    // why: an icon button is 48dp around a 24dp icon, so this puts the back arrow and the last action's icon on the window margin
    val iconInset = (margin - 12.dp).coerceAtLeast(0.dp)
    Surface(
        modifier.then(if (scroll == null) Modifier else scroll.searchBarScrollBehaviorModifier).fillMaxWidth()
            .semantics { isTraversalGroup = true },
        color = chrome,
    ) {
        // why: inside the surface, so the gap above the field takes the bar colour
        Row(Modifier.windowInsetsPadding(barInsets()).padding(start = if (onBack == null) margin else iconInset, end = iconInset), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back), onBack, Modifier.padding(end = Spacing.xs))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                SearchBar(state, inputField, Modifier.padding(vertical = Spacing.xs).widthIn(max = SearchFieldMax).fillMaxWidth().onSizeChanged { onFieldWidth(it.width) })
            }
            Row(Modifier.padding(start = Spacing.xs), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

/** Material's widest search bar. */
private val SearchFieldMax = 720.dp
