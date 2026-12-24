package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.parseSearchKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.searching
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.view
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowsePlace
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CreatorAvatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JustifiedCell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaEntry
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ScrollToTopOnReselect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SearchField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SourceBadge
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewOptions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.metaLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberSearchSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.searchedKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.viewIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.AddToMediaLinkScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_hint_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_hint_type
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_hint_type_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_manage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_no_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_open_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_subscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_subscribed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_where_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.explore_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_browse
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import kotlinx.coroutines.CoroutineScope
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * What a Browse page's frame does besides searching (docs/ui.md), handed down from [BrowseViewModel]: the cards' item [menu], [subscribe] for their
 * Subscribe action, and the search results' density, hide-subscribed and SFW switches.
 */
@Stable
internal class BrowseFrameEvents(
    val menu: ItemMenuEvents,
    val subscribe: suspend (String, CreatorRef, Set<Long>, List<String>) -> Unit,
    val setSearchDensity: (FeedDensity) -> Unit,
    val setHideSubscribed: (Boolean) -> Unit,
    val turnSfwOff: () -> Unit,
    /** What narrows the results the search has loaded. */
    val filters: FacetFilters,
)

/**
 * The frame of every Browse page that searches: the search field [session] of [place] (its hint and the sources it asks, [scopeKeys]), [header] under it,
 * then [content] while no search is under way, or the results grouped by source. [where] names the place in "N results for “q” in …".
 * Without a search field (no source of the place can search) the bar is a plain one titled [title]. [ui] is Browse's state and [events] what its cards and results do.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
// why: the page shows its content or the search results, never both, and its state lives in the session
@Suppress("ContentSlotReused")
internal fun BrowseFrame(
    session: SearchField,
    ui: BrowseUiState,
    events: BrowseFrameEvents,
    place: BrowsePlace,
    scopeKeys: List<String>,
    hint: String,
    where: String,
    title: String,
    onPlay: (PlayItem) -> Unit,
    actions: @Composable RowScope.(Dp) -> Unit = {},
    header: @Composable () -> Unit = {},
    extensions: ExtensionRepository? = null,
    device: DeviceState? = null,
    prefs: PrefStore? = null,
    content: @Composable (ShelfEnv) -> Unit,
) {
    // why: before the first frame, so a search from somewhere else never shows for a frame; an effect would run after it
    @Suppress("RememberReturnType")
    remember(session, place) { session.enter(place) }
    // why: null until loaded, so the first frame is not "install an extension"
    val installed = ui.sources.installed
    val st by session.search.state.collectAsStateWithLifecycle()
    val subscribe = rememberSubscribe(ui, events.subscribe)
    val shell = LocalShell.current
    val ss = rememberSearchSources(ui.sources, ui.keys)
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
            val env = rememberShelfEnv(ui, events.menu, width, onPlay, subscribe, prefs)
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
                SearchResults(session, st, view, keys, everything, name, env, ui.searchDensity, events.setSearchDensity, ui.hideSubscribed, events.setHideSubscribed, events.turnSfwOff, extensions = extensions, device = device, prefs = prefs, filters = events.filters) { source -> shell.nav.openBrowseResults(BrowseResultsRoute(source, st.searched)) }
            }
        }
    }
}

/** Browse's home: the type bar, then the picked type's sources and pinned shelves; a search from it asks the type's sources. A card's tap goes to [onPlay]. */
@Composable
internal fun BrowseScreen(session: BrowseViewModel, onPlay: (PlayItem) -> Unit) {
    val state by session.uiState.collectAsStateWithLifecycle()
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val prefs = koinInject<PrefStore>()
    val browse = state.sources.browseSources.orEmpty()
    val feedable = browse.feedable()
    val searchable = browse.filter { Capability.SEARCH in it.capabilities }
    val view = rememberCatalogView(session, feedable)
    val type = pickedType(view.state.types, state.type)
    val homeGrid = rememberLazyGridState()
    var scrolledType by remember { mutableStateOf(type) }
    var managing by rememberSaveable { mutableStateOf(false) }
    val shell = LocalShell.current
    ScrollToTopOnReselect(BrowseRoute, session.field.grid)
    ScrollToTopOnReselect(BrowseRoute, homeGrid)
    LaunchedEffect(type) {
        if (scrolledType != type) {
            scrolledType = type
            homeGrid.scrollToItem(0)
        }
    }
    val everything = searchable.map { it.key }
    val own = homeScope(type, searchable, view.state)
    val whole = own.isEmpty() || type == null
    val typeName = type?.let { browseTypeName(it).lowercase() }
    val hint = when {
        whole || typeName == null -> stringResource(Res.string.browse_hint_all)

        // why: a phone's field has room for what is searched only
        shell.window.atLeastMedium -> pluralStringResource(Res.plurals.browse_hint_type_in, own.size, typeName, own.size)

        else -> stringResource(Res.string.browse_hint_type, typeName)
    }
    BrowseFrame(
        session.field,
        state,
        session.frame,
        BrowsePlace.Home,
        if (whole) everything else own,
        hint,
        where = if (whole || typeName == null) stringResource(Res.string.browse_where_all) else typeName,
        title = stringResource(Res.string.nav_browse),
        onPlay = onPlay,
        actions = { width ->
            SfwAction(state.sfw, session::setSfw)
            val manage = if (!view.provisional && !view.state.hidden && type != null) ({ managing = true }) else null
            BrowseActions(state.density, width, manage, state.sfw, session::setSfw) { session.setDensity(LayoutScreen.BROWSE, it) }
        },
        header = {
            BrowseTypeBar(view.state.types, type, {
                session.selectType(it)
            })
        },
        extensions = extensions,
        device = device,
        prefs = prefs,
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
                HomeLoading(view.state, env, onRetry = view.retrySource, extensions = extensions, device = device) { EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_none)) }
            }

            else -> {
                LoadingBar(view.state.loading)
                TypeHome(view, type, homeGrid, env, { shell.nav.openBrowseSource(BrowseSourceRoute(it)) }, { shell.nav.openBrowseSection(BrowseSectionRoute(it.sourceKey, it.sectionId)) }, extensions = extensions, device = device)
            }
        }
    }
    if (managing && !view.provisional) {
        val icons = state.sources.sourceIcons
        val texts = LocalExtensionTexts.current
        val names = browse.associate { it.key to texts.of(it.extensionId, it.name) }
        ManageShelves(view, names, icons, type) { managing = false }
    }
}

/** Browse's own actions: Manage shelves ([onManage], null while nothing can be pinned) beside the overflow that holds View; on a compact window the overflow has both, which leaves the bar to the search. */
@Composable
internal fun BrowseActions(density: FeedDensity, width: Dp, onManage: (() -> Unit)?, sfw: SfwToggle = SfwToggle(), onSfw: (Boolean) -> Unit = {}, onDensity: (FeedDensity) -> Unit) {
    var view by remember { mutableStateOf(false) }
    val beside = LocalShell.current.window.atLeastMedium
    val manage = stringResource(Res.string.browse_manage)
    if (beside && onManage != null) BarAction(Icons.Default.Tune, manage, onManage)
    Box {
        OverflowAction { close ->
            if (!beside && onManage != null) {
                OverflowItem(manage, Icons.Default.Tune) {
                    close()
                    onManage()
                }
            }
            OverflowItem(stringResource(CoreRes.string.feed_view), viewIcon(density)) {
                close()
                view = true
            }
            SfwItem(sfw) { on ->
                close()
                onSfw(on)
            }
        }
        if (view) ViewOptions(LayoutScreen.BROWSE, density, width, onDensity, { view = false })
    }
}

/** One search result or shelf entry: a card with a Subscribe action for its channel; [showSource] draws the source badge. [cell] is its place in a shelf's row, null in a grid of columns and in a list, and [seriesBadge] says on its cover that it is a series. */
@Composable
internal fun SourcedEntry(
    sourced: SourcedItem,
    layout: GridLayout,
    env: ShelfEnv,
    showSource: Boolean = true,
    cell: JustifiedCell? = null,
    seriesBadge: Boolean = true,
) {
    val (source, item, sourceId) = sourced
    val key = sourceKey(source, sourceId)
    var linking by remember { mutableStateOf(false) }
    val creator = item.creator
    val subscribed = creator != null && env.subs.any { it.source == source && it.creatorId == creator.id }
    val play = remember(item, source, sourceId) { item.toPlayItem(source, sourceId) }
    // why: the card draws a blurred item's channel masked, so what its menu says of the channel is masked too
    val masked = rememberVisibility(play) == ContentVisibility.BLUR
    // why: the media link dialog names the series, so a blurred card does not offer it, as on the detail pages
    val seriesMember = if (item.kind == ItemKind.SERIES && !masked) sourced.asMember() else null
    val actions = listOfNotNull(
        creator?.let {
            ItemAction(
                stringResource(if (subscribed) Res.string.browse_subscribed else Res.string.browse_subscribe, if (masked) it.name.masked() else it.name),
                if (subscribed) Icons.Default.Check else Icons.Default.Add,
                enabled = !subscribed,
            ) { env.onSubscribe(SubscribeRequest(source, it, masked)) }
        },
        seriesMember?.let { ItemAction(stringResource(CoreRes.string.media_link_menu), Icons.Default.Link) { linking = true } },
    )
    val badge = if (showSource) SourceBadge(env.names[key] ?: source, env.icons[key]) else null
    // why: enlarged words need the room a wide cover has, so a cover is measured in what it holds at the normal size
    if (cell != null && !cell.copy(width = cell.width / shelfGrowth()).roomy) {
        // why: a cover has no room beside its title for a menu button, so its menu stays on a long press, a right click and a screen reader's action
        MediaCard(env.statuses.of(play), env.menu, { env.onOpen(play) }, meta = creatorLine(play), compact = true, actions = actions, source = badge, cell = cell, seriesBadge = seriesBadge)
    } else {
        MediaEntry(
            env.statuses.of(play), env.menu, { env.onOpen(play) }, layout,
            meta = metaLine(creatorLine(play), item.publishedAtMillis), compactMeta = creatorLine(play),
            actions = actions,
            source = badge,
            creatorAvatar = creator?.let { c -> CreatorAvatar(c.avatar ?: env.subs.firstOrNull { it.source == source && it.creatorId == c.id }?.avatar) },
            cell = cell,
            seriesBadge = seriesBadge,
        )
    }
    if (linking && seriesMember != null) AddToMediaLinkScreen(seriesMember) { linking = false }
}

/** Whether the covers of these items say which are series: among comics and books alone each is one, so the word tells nothing. */
internal fun List<SourcedItem>.tellSeries(): Boolean = any { !it.item.type.readable }

/** Items of a section's or a search's list: one card each; [seriesBadge] is what the whole list on screen says ([tellSeries]). */
internal fun LazyGridScope.sourcedItems(
    list: List<SourcedItem>,
    layout: GridLayout,
    env: ShelfEnv,
    showSource: Boolean = true,
    seriesBadge: Boolean = true,
) = items(list, key = { "${it.key}/${it.item.id}" }, contentType = { "item" }) { sourced ->
    SourcedEntry(sourced, layout, env, showSource, seriesBadge = seriesBadge)
}
