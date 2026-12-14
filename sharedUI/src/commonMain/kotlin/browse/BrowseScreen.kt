package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.parseSearchKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.searching
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.view
import io.gitlab.marcosfariasdev.tyba.sharedui.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.CreatorAvatar
import io.gitlab.marcosfariasdev.tyba.sharedui.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.Routes
import io.gitlab.marcosfariasdev.tyba.sharedui.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.SfwAction
import io.gitlab.marcosfariasdev.tyba.sharedui.SourceBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.ViewAction
import io.gitlab.marcosfariasdev.tyba.sharedui.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.metaLine
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberBrowseSources
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberInstalled
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberSearchSources
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberSourceIcons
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
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.text
import io.gitlab.marcosfariasdev.tyba.sharedui.title
import io.gitlab.marcosfariasdev.tyba.sharedui.windowMargin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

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
    session: SearchField,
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
    val installed = rememberInstalled(library)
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
internal fun BrowseScreen(session: BrowseViewModel) {
    // why: the shared bar actions, densities and sources below still read Library until their own features move
    val library = LocalPlayerUi.current.library
    val state by session.uiState.collectAsState()
    val browse = rememberBrowseSources(library).orEmpty()
    val feedable = browse.feedable()
    val searchable = browse.filter { Capability.SEARCH in it.capabilities }
    val view = rememberCatalogView(session, feedable)
    val type = pickedType(view.state.types, state.type)
    var managing by rememberSaveable { mutableStateOf(false) }
    val shell = LocalShell.current
    ScrollToTopOnReselect(Routes.BROWSE, session.field.grid)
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
    val density = rememberDensity(library.prefs, LayoutScreen.BROWSE)
    BrowseFrame(
        library, session.field, BrowsePlace.Home, if (whole) everything else own, hint,
        where = if (whole || typeName == null) stringResource(Res.string.browse_where_all) else typeName,
        title = stringResource(Res.string.nav_browse),
        actions = { width ->
            SfwAction(library)
            if (!view.provisional && !view.state.hidden && type != null) BarAction(Icons.Default.Edit, stringResource(Res.string.browse_manage), { managing = true })
            ViewAction(library, LayoutScreen.BROWSE, density, width)
        },
        header = {
            BrowseTypeBar(view.state.types, type, {
                session.selectType(it)
            })
        },
    ) { env ->
        when {
            searchable.isEmpty() && feedable.isEmpty() -> EmptyState(
                Icons.Default.Explore,
                stringResource(Res.string.browse_no_extensions),
                actionLabel = stringResource(Res.string.browse_open_extensions),
                onAction = { shell.nav.openSettings(SettingsCategory.SOURCES) },
            )

            feedable.isEmpty() -> EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_none))

            type == null -> {
                LoadingBar(view.state.loading)
                HomeLoading(view.state, env, onRetry = view.retrySource) { EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_none)) }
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
