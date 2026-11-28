package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.browseCatalog
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseSearchKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.removeSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searching
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.suggestionsSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.view
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_hint_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_hint_type
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_manage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_no_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_open_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_subscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_subscribed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_where_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.explore_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_browse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Browse's UI state, owned by App so it outlives the Browse destination: back from a channel, playlist or video shows the same query, results and scroll. */
internal class BrowseSession(private val library: Library, val scope: CoroutineScope) {
    var query by mutableStateOf("")

    /** The query the results on screen are for. Closing the search without submitting puts the field back to it. */
    var submitted by mutableStateOf("")
        private set

    /** The one source a typed key prefix (`!yt cats`) chose, which overrides the place's own scope. */
    var only by mutableStateOf<String?>(null)

    /** "Search everywhere": the query goes to every searchable source, not only the place's. */
    var widened by mutableStateOf(false)

    /** Where the search on screen was made; entering another place drops it, so a source page never shows a type's results. */
    var place: BrowsePlace = BrowsePlace.Home
        private set
    val grid = LazyGridState()
    val homeGrid = LazyGridState()

    /** The type the home grid was last scrolled for, so coming back to it keeps its scroll and picking another type starts at the top. */
    var homeType: ContentType? = null
    val search = library.searchSession(scope)

    /** The search of a "See all N" page: one source's full results, apart from the grouped results. */
    val resultsSearch = library.searchSession(scope)

    /** The "See all" page [resultsSearch] holds the results of. */
    var resultsFor: BrowseResultsRoute? = null
    val catalog = library.browseCatalog(scope)
    val suggestions = library.suggestionsSession(scope)

    /** Counts Ctrl+K presses; each one opens Browse's field and focuses it. */
    var focusRequests by mutableIntStateOf(0)
        private set

    fun requestFocus() {
        focusRequests++
    }

    /** The suggestion row the arrow keys moved to (past searches, then the sources'); -1: none, Enter searches the typed text. */
    var highlighted by mutableIntStateOf(-1)

    /** A screen of Browse is shown at [at]: a search made somewhere else goes. */
    fun enter(at: BrowsePlace) {
        if (place == at) return
        place = at
        clear()
    }

    /** Typing in either field: a `<trigger><key> ` prefix scopes the search to that source and leaves the rest as text. [place]: the place's own keys. */
    fun onType(text: String, trigger: String, keys: Map<String, String>, searchable: List<String>, place: List<String>): String {
        var out = text
        if (searchable.size > 1) {
            parseSearchKey(text, trigger, keys)?.takeIf { it.first in searchable }?.let { (source, rest) ->
                only = source
                out = rest
            }
        }
        query = out
        offer(searchedKeys(only, widened, place, searchable))
        return out
    }

    /** The field gained focus or its text changed: offer past searches and the sources' suggestions for [query] from [scope]'s sources. */
    fun offer(scope: List<String>) {
        highlighted = -1
        suggestions.onQuery(query, scope)
    }

    /** Back to the place's content: an empty query shows it, not stale results. The scope goes back to the place's. [keepOffers]: the search is still open, so past searches stay offered. */
    fun clear(keepOffers: Boolean = false) {
        query = ""
        submitted = ""
        only = null
        widened = false
        search.clear()
        if (!keepOffers) closeSuggestions()
    }

    fun closeSuggestions() {
        highlighted = -1
        suggestions.clear()
    }

    /** A search for [q] from either field, made at [at] (the Feed's search box asks from Browse's home). */
    fun submit(q: String, at: BrowsePlace = place) {
        if (place != at) {
            place = at
            only = null
            widened = false
        }
        query = q
        submitted = q
        scope.launch { grid.scrollToItem(0) }
        search.submit(q)
        closeSuggestions()
    }

    fun forget(q: String) {
        scope.launch { library.removeSearch(q) }
    }

    /** Up and Down move through the offered rows, Enter on one searches it with [pick]; true when the key was used. */
    fun suggestionKey(e: KeyEvent, pick: (String) -> Unit): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        val rows = suggestions.state.value.let { it.history + it.sources }
        if (rows.isEmpty()) return false
        return when (e.key) {
            Key.DirectionDown -> {
                highlighted = (highlighted + 1).coerceAtMost(rows.lastIndex)
                true
            }

            Key.DirectionUp -> {
                highlighted = (highlighted - 1).coerceAtLeast(-1)
                true
            }

            Key.Enter, Key.NumPadEnter -> rows.getOrNull(highlighted)?.let {
                pick(it)
                true
            } ?: false

            else -> false
        }
    }
}

/**
 * The frame of every Browse page that searches: the search field of [place] (its hint and the sources it asks, [scopeKeys]), [header] under it,
 * then [content] while no search is under way, or the results grouped by source. [where] names the place in "N results for “q” in …".
 * Without a search field (no source of the place can search) the bar is a plain one titled [title].
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
// why: the page shows its content or the search results, never both, and its state lives in the session
@Suppress("ContentSlotReused")
internal fun BrowseFrame(
    library: Library,
    session: BrowseSession,
    place: BrowsePlace,
    scopeKeys: List<String>,
    hint: String,
    where: String,
    title: String,
    actions: @Composable RowScope.(Dp) -> Unit = {},
    header: @Composable () -> Unit = {},
    content: @Composable (ShelfEnv) -> Unit,
) {
    // why: before the first frame, so a search from somewhere else never shows for a frame; an effect would run after it
    @Suppress("RememberReturnType")
    remember(session, place) { session.enter(place) }
    // why: null until loaded, so the first frame is not "install an extension"
    val installed by remember { library.installedExtensions() }.collectAsState(null)
    val st by session.search.state.collectAsState()
    val subscribe = rememberSubscribe(library)
    val shell = LocalShell.current
    val ss = rememberSearchSources(library)
    val everything = ss.sources.map { it.key }
    val keys = searchedKeys(session.only, session.widened, scopeKeys, everything)
    // why: a page under another one in the back stack can still be composed while it slides away; only the place that is shown sets what the search asks
    DisposableEffect(keys) {
        if (session.place == place) session.search.setScope(keys)
        onDispose {}
    }
    val view = st.view(false)
    val searching = view.searching
    DisposableEffect(Unit) { onDispose { session.closeSuggestions() } }
    val bar = rememberSearchBarState()
    LaunchedEffect(session.focusRequests) {
        if (session.focusRequests > 0) bar.animateToExpanded()
    }
    val margin = shell.window.windowMargin
    CompositionLocalProvider(LocalGridMargin provides margin) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = maxWidth
            val env = rememberShelfEnv(library, width, subscribe)
            Column(Modifier.fillMaxSize()) {
                if (installed == null || keys.isEmpty()) {
                    AppBar(title) { actions(width) }
                } else {
                    BrowseSearchBar(
                        session,
                        bar,
                        hint,
                        keys,
                        onQuery = {
                            val text = session.onType(it, ss.trigger, ss.keys, everything, scopeKeys)
                            if (text.isBlank() && !st.loading) session.clear(keepOffers = true)
                        },
                        onSubmit = { q -> if (q.isNotBlank()) session.submit(q, place) },
                    ) { actions(width) }
                }
                if (installed == null) return@Column
                header()
                LoadingBar(st.loading)
                if (!searching) {
                    content(env)
                    return@Column
                }
                val name = session.only?.let { env.names[it] } ?: if (session.widened) stringResource(Res.string.browse_where_all) else where
                SearchResults(session, st, view, keys, everything, name, env) { source -> shell.nav.openBrowseResults(BrowseResultsRoute(source, st.searched)) }
            }
        }
    }
}

/** Browse's home: the type bar, then the picked type's sources and pinned shelves; a search from it asks the type's sources. */
@Composable
internal fun BrowseScreen(library: Library, session: BrowseSession) {
    val browse = rememberBrowseSources(library).orEmpty()
    val feedable = browse.feedable()
    val searchable = browse.filter { Capability.SEARCH in it.capabilities }
    val view = rememberCatalogView(library, session, feedable)
    val stored = rememberPref(library, BrowseTypePref)
    val type = pickedType(view.state.types, stored.value)
    var managing by rememberSaveable { mutableStateOf(false) }
    val shell = LocalShell.current
    ScrollToTopOnReselect(Routes.BROWSE, session.grid)
    ScrollToTopOnReselect(Routes.BROWSE, session.homeGrid)
    LaunchedEffect(type) {
        if (session.homeType != type) {
            session.homeType = type
            session.homeGrid.scrollToItem(0)
        }
    }
    val everything = searchable.map { it.key }
    val own = homeScope(type, searchable, view.state)
    val whole = own.isEmpty() || type == null
    val typeName = type?.let { browseTypeName(it).lowercase() }
    val hint = if (whole || typeName == null) stringResource(Res.string.browse_hint_all) else stringResource(Res.string.browse_hint_type, typeName)
    val density by remember { library.density(LayoutScreen.BROWSE) }.collectAsState(null)
    BrowseFrame(
        library, session, BrowsePlace.Home, if (whole) everything else own, hint,
        where = if (whole || typeName == null) stringResource(Res.string.browse_where_all) else typeName,
        title = stringResource(Res.string.nav_browse),
        actions = { width ->
            if (!view.provisional && !view.state.hidden && type != null) BarAction(Icons.Default.Edit, stringResource(Res.string.browse_manage), { managing = true })
            ViewAction(library, LayoutScreen.BROWSE, density, width)
        },
        header = {
            BrowseTypeBar(view.state.types, type, {
                session.widened = false
                stored.set(it)
            })
        },
    ) { env ->
        when {
            searchable.isEmpty() && feedable.isEmpty() -> EmptyState(
                Icons.Default.Explore,
                stringResource(Res.string.browse_no_extensions),
                actionLabel = stringResource(Res.string.browse_open_extensions),
                onAction = { shell.nav.openSettings(SettingsCategory.EXTENSIONS) },
            )

            feedable.isEmpty() -> EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_none))

            type == null -> {
                LoadingBar(view.state.loading)
                HomeLoading(view.state, env) { EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_none)) }
            }

            else -> {
                LoadingBar(view.state.loading)
                TypeHome(view, type, session.homeGrid, env, { shell.nav.openBrowseSource(BrowseSourceRoute(it)) }, { shell.nav.openBrowseSection(BrowseSectionRoute(it.sourceKey, it.sectionId)) })
            }
        }
    }
    if (managing && !view.provisional) {
        val icons = rememberSourceIcons(library)
        val texts = LocalExtensionTexts.current
        val names = browse.associate { it.key to texts.of(it.extensionId, it.name) }
        ManageShelves(view, names, icons, type) { managing = false }
    }
}

/** One search result or shelf entry: a card with a Subscribe action for its channel; [portrait] is a comic's cover, [showSource] the source badge. */
@Composable
internal fun SourcedEntry(
    sourced: SourcedItem,
    layout: GridLayout,
    subs: List<Subscription>,
    names: Map<String, String>,
    icons: Map<String, ByteArray>,
    onSubscribe: (Pair<String, CreatorRef>) -> Unit,
    portrait: Boolean = false,
    showSource: Boolean = true,
) {
    val (source, item, sourceId) = sourced
    val key = sourceKey(source, sourceId)
    val player = LocalPlayerUi.current
    var linking by remember { mutableStateOf(false) }
    val seriesMember = if (item.kind == ItemKind.SERIES) sourced.asMember() else null
    val creator = item.creator
    val subscribed = creator != null && subs.any { it.source == source && it.creatorId == creator.id }
    val play = remember(item, source, sourceId) { item.toPlayItem(source, sourceId) }
    MediaEntry(
        play, { player.open(play) }, layout,
        meta = metaLine(creatorLine(play), item.publishedAtMillis), compactMeta = creatorLine(play),
        actions = listOfNotNull(
            creator?.let {
                ItemAction(
                    stringResource(if (subscribed) Res.string.browse_subscribed else Res.string.browse_subscribe, it.name),
                    if (subscribed) Icons.Default.Check else Icons.Default.Add,
                    enabled = !subscribed,
                ) { onSubscribe(source to it) }
            },
            seriesMember?.let { ItemAction(stringResource(Res.string.media_link_menu), Icons.Default.Link) { linking = true } },
        ),
        source = if (showSource) SourceBadge(names[key] ?: source, icons[key]) else null,
        creatorAvatar = creator?.let { c -> CreatorAvatar(c.avatar ?: subs.firstOrNull { it.source == source && it.creatorId == c.id }?.avatar) },
        portrait = portrait,
    )
    if (linking && seriesMember != null) AddToMediaLinkPicker(player.library, seriesMember) { linking = false }
}

/** Items of a section's or a search's list: one card each. */
internal fun LazyGridScope.sourcedItems(
    list: List<SourcedItem>,
    layout: GridLayout,
    env: ShelfEnv,
    portrait: Boolean = false,
    showSource: Boolean = true,
) = items(list, key = { "${it.key}/${it.item.id}" }, contentType = { "item" }) { sourced ->
    SourcedEntry(sourced, layout, env.subs, env.names, env.icons, env.onSubscribe, portrait, showSource)
}
