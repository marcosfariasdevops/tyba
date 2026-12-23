package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowsePlace
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PushedRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.icon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.majorityCardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHiddenSourced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_hint_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_no_results
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_pair
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_results_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sections
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_source_no_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_subscribed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_explore_hidden
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.explore_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** A card's ask to follow [creator] of [source]; [masked] when the content gate blurs the card, whose channel nothing may name then. */
internal data class SubscribeRequest(val source: String, val creator: CreatorRef, val masked: Boolean)

/** The Subscribe flow of a card's action: returns what opens it, and draws its dialog over [ui]'s groups; confirming runs [subscribe]. */
@Composable
internal fun rememberSubscribe(ui: BrowseUiState, subscribe: suspend (String, CreatorRef, Set<Long>, List<String>) -> Unit): (SubscribeRequest) -> Unit {
    var to by remember { mutableStateOf<SubscribeRequest?>(null) }
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    to?.let { (source, creator, masked) ->
        SubscribeDialog(ui.groups, source, creator, { to = null }, masked = masked) { ticked, pending ->
            subscribe(source, creator, ticked, pending)
            scope.launch { notices.show(getString(Res.string.browse_subscribed, if (masked) creator.name.masked() else creator.name)) }
        }
    }
    return { to = it }
}

/** What the cards of a pushed Browse page need: the subscriptions, the sources' names and icons, the Browse layout, and what a card's menu and tap ([onPlay]) do. */
@Composable
internal fun rememberShelfEnv(ui: BrowseUiState, menu: ItemMenuEvents, width: androidx.compose.ui.unit.Dp, onPlay: (PlayItem) -> Unit, onSubscribe: (SubscribeRequest) -> Unit, prefs: PrefStore? = null): ShelfEnv {
    val browse = ui.sources.browseSources.orEmpty()
    val texts = LocalExtensionTexts.current
    // why: by source key; a plain extension id also resolves, for items listed without a source id
    val names = ui.sources.names + browse.associate { it.key to texts.of(it.extensionId, it.name) }
    return ShelfEnv(width, ui.subs, names, ui.sources.sourceIcons, ui.density, menu, onPlay, ui.statuses, onSubscribe, prefs, browse.associate { it.key to it.languages })
}

@Composable
private fun SourcePageHeader(name: String, icon: ByteArray?, subtitle: String?, searchable: Boolean, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back), onBack)
        ExtensionIcon(name, icon, 40.dp)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // why: the bar has no search field then, and nothing else says that it is the source that cannot
            if (!searchable) Text(stringResource(Res.string.browse_source_no_search), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A source's page: a search field that asks only this source, its header, then the pinned sections as shelves and the rest as chips. */
@Composable
internal fun BrowseSourceScreen(session: BrowseViewModel, route: BrowseSourceRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit) {
    val ui by session.uiState.collectAsStateWithLifecycle()
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val prefs = koinInject<PrefStore>()
    val browse = ui.sources.browseSources.orEmpty()
    val source = browse.firstOrNull { it.key == route.source }
    val view = rememberCatalogView(session, browse.feedable())
    val icons = ui.sources.sourceIcons
    val texts = LocalExtensionTexts.current
    val shell = LocalShell.current
    val name = source?.let { texts.of(it.extensionId, it.name) } ?: route.source
    val cat = view.state.sources.firstOrNull { it.key == route.source }
    val searchable = source != null && Capability.SEARCH in source.capabilities
    val grid = rememberLazyGridState()
    val types = cat?.types.orEmpty().sortedBy { it.ordinal }.map { browseTypeName(it) }.joinToString(", ")
    val count = cat?.sections?.size?.let { pluralStringResource(Res.plurals.browse_sections, it, it) }
    val subtitle = listOfNotNull(types.takeIf { it.isNotEmpty() }, count).let { parts ->
        if (parts.size == 2) stringResource(Res.string.browse_pair, parts[0], parts[1]) else parts.firstOrNull()
    }
    BrowseFrame(
        session.field,
        ui,
        session.frame,
        BrowsePlace.Source(route.source),
        if (searchable) listOf(route.source) else emptyList(),
        hint = stringResource(Res.string.browse_hint_source, name),
        where = name,
        title = name,
        onPlay = onPlay,
        header = { SourcePageHeader(name, icons[route.source], subtitle, searchable || source == null, onBack) },
        extensions = extensions,
        device = device,
        prefs = prefs,
    ) { env ->
        if (cat == null) {
            LoadingBar(true)
        } else {
            LoadingBar(view.provisional || (cat.sections == null && cat.error == null))
            SourcePageBody(view, cat, grid, env, extensions, device) { id -> shell.nav.openBrowseSection(BrowseSectionRoute(route.source, id)) }
        }
    }
}

/** A section's page: its feed as a paged grid, with a pin action in the bar. */
@Composable
internal fun BrowseSectionScreen(session: BrowseViewModel, route: BrowseSectionRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit) {
    val ui by session.uiState.collectAsStateWithLifecycle()
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val prefs = koinInject<PrefStore>()
    val browse = ui.sources.browseSources.orEmpty()
    val view = rememberCatalogView(session, browse.feedable())
    val texts = LocalExtensionTexts.current
    val feed = remember(session, route) { session.catalog.section(route.source, route.section) }
    val st by feed.state.collectAsStateWithLifecycle()
    val end by feed.end.collectAsStateWithLifecycle()
    val more by feed.more.collectAsStateWithLifecycle()
    val subscribe = rememberSubscribe(ui, session::subscribe)
    val shell = LocalShell.current
    val pin = ShelfPin(route.source, route.section)
    val section = view.state.sectionOf(pin)
    val ext = parseSourceKey(route.source).first
    val sourceName = browse.firstOrNull { it.key == route.source }?.let { texts.of(it.extensionId, it.name) } ?: route.source
    val title = (section?.title ?: view.labels[pin]?.title)?.let { texts.of(ext, it) } ?: ""
    val subtitle = section?.type?.let { stringResource(Res.string.browse_pair, sourceName, browseTypeName(it)) } ?: sourceName
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val env = rememberShelfEnv(ui, session.menu, width, onPlay, subscribe, prefs)
        Column(Modifier.fillMaxSize()) {
            AppBar(title, onBack = onBack, subtitle = subtitle) {
                if (!view.provisional && !view.state.hidden) PinButton(pin in view.state.pins) { view.toggle(pin) }
            }
            LoadingBar(st.loading)
            st.error?.let { msg ->
                BrowseInlineError(
                    msg,
                    sourceName = sourceName,
                    onOpenSettings = { openExtensionSettings(shell, route.source) },
                    onRetry = { feed.loadMore() },
                    tag = "section-error",
                    errorCause = st.errorCause,
                    extensions = extensions,
                    device = device,
                )
            }
            val layout = gridLayout(env.density, width)
            val lastShape = rememberPref(prefs, lastCardShapePref("shelf/${route.source}/${route.section}"))
            val shape = section?.type?.let { cardShape(it) } ?: lastShape.value
            val written = remember(route) { mutableStateOf(false) }
            LaunchedEffect(st.items, st.loading, section?.type) {
                if (st.loading || st.items.isEmpty() || section?.type != null || written.value) return@LaunchedEffect
                val majority = majorityCardShape(st.items.map { it.item.cardShape }) ?: return@LaunchedEffect
                written.value = true
                if (lastShape.value != majority) prefs.set(lastCardShapePref("shelf/${route.source}/${route.section}"), majority)
            }
            val gateHid = LocalContentGate.current.emptiedBy(st.items, { it.source }, { it.item.contentRating })
            when {
                view.state.hidden -> EmptyState(Icons.Default.Explore, stringResource(Res.string.distractions_explore_hidden))

                st.loading && st.loaded == 0 -> MediaGrid(layout) { loadingSkeletons(layout, shape = shape) }

                st.loaded == 0 && st.error == null -> EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_empty))

                gateHid != null -> GateOrEmpty(gateHid, session::turnSfwOff) {}

                else -> {
                    val shown = st.items.withoutHiddenSourced()
                    val tellSeries = shown.tellSeries()
                    MediaGrid(layout, rememberLazyGridState()) {
                        sourcedItems(shown, layout, env, showSource = false, seriesBadge = tellSeries)
                        pagedTail(feed, more, end, shown.size, layout, shape = shape)
                    }
                }
            }
        }
    }
}

/** "See all N": every result of a search in one source, paged. */
@Composable
internal fun BrowseResultsScreen(session: BrowseViewModel, route: BrowseResultsRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit) {
    val ui by session.uiState.collectAsStateWithLifecycle()
    val extensions = koinInject<ExtensionRepository>()
    val device = koinInject<DeviceState>()
    val prefs = koinInject<PrefStore>()
    val search = session.resultsSearch
    // why: the same page again (back from a card) keeps its results; another source or query starts over
    DisposableEffect(route) {
        session.showResults(route)
        onDispose {}
    }
    val st by search.state.collectAsStateWithLifecycle()
    val end by search.end.collectAsStateWithLifecycle()
    val more by search.more.collectAsStateWithLifecycle()
    val subscribe = rememberSubscribe(ui, session::subscribe)
    val shell = LocalShell.current
    val texts = LocalExtensionTexts.current
    val browse = ui.sources.browseSources.orEmpty()
    val name = browse.firstOrNull { it.key == route.source }?.let { texts.of(it.extensionId, it.name) } ?: route.source
    val lastShape = rememberPref(prefs, lastCardShapePref("search/${route.source}"))
    val written = remember(route) { mutableStateOf(false) }
    LaunchedEffect(st.results, st.loading) {
        val list = st.results
        if (st.loading || list.isNullOrEmpty() || written.value) return@LaunchedEffect
        val majority = majorityCardShape(list.map { it.item.cardShape }) ?: return@LaunchedEffect
        written.value = true
        if (lastShape.value != majority) prefs.set(lastCardShapePref("search/${route.source}"), majority)
    }
    val grid = rememberLazyGridState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val env = rememberShelfEnv(ui, session.menu, width, onPlay, subscribe, prefs)
        Column(Modifier.fillMaxSize()) {
            AppBar(stringResource(Res.string.browse_results_in, route.query, name), onBack = onBack)
            LoadingBar(st.loading)
            val failure = st.error ?: st.failed.values.firstOrNull()
            val failureCause = if (st.error != null) st.errorCause else st.failedCauses.values.firstOrNull()
            failure?.let { msg ->
                val retryLoadMore = st.error == null && st.failed.keys.any { it in st.cursors }
                BrowseInlineError(
                    msg,
                    sourceName = name,
                    onOpenSettings = { openExtensionSettings(shell, route.source) },
                    onRetry = { if (retryLoadMore) search.loadMore() else search.submit(route.query) },
                    tag = "results-error",
                    errorCause = failureCause,
                    extensions = extensions,
                    device = device,
                )
            }
            val layout = gridLayout(env.density, width)
            val list = st.results
            val shape = lastShape.value
            val gateHid = list?.let { LocalContentGate.current.emptiedBy(it, { r -> r.source }, { r -> r.item.contentRating }) }
            when {
                list == null -> if (st.loading) MediaGrid(layout) { loadingSkeletons(layout, shape = shape) }

                list.isEmpty() && !st.loading -> EmptyState(Icons.Default.Explore, stringResource(Res.string.browse_no_results))

                gateHid != null -> GateOrEmpty(gateHid, session::turnSfwOff) {}

                else -> {
                    val shown = list.withoutHiddenSourced()
                    FilteredResults(shown, listOf(route.source), env.names, session.resultsFilters, width) { results, mainWidth ->
                        val mainLayout = gridLayout(env.density, mainWidth)
                        val tellSeries = results.rows.tellSeries()
                        MediaGrid(mainLayout, grid) {
                            if (results.narrowed) {
                                item(key = "head", span = { GridItemSpan(maxLineSpan) }, contentType = "head") { LoadedCount(results, Modifier.padding(start = mainLayout.inset, top = Spacing.sm)) }
                            }
                            sourcedItems(results.rows, mainLayout, env, showSource = false, seriesBadge = tellSeries)
                            if (results.narrowed) {
                                if (more) narrowedTail(end, search::loadMore)
                            } else {
                                pagedTail(search, more, end, shown.size, mainLayout, shape = majorityCardShape(shown.map { it.item.cardShape }) ?: shape)
                            }
                        }
                    }
                }
            }
        }
    }
}
