package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.gateSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseResultsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseSectionRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.core.majorityCardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHiddenSourced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_no_results
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_pair
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_pin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_results_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_subscribed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_unpin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_explore_hidden
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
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
    val subscribe = rememberSubscribe(ui, session::subscribe)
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
                if (!view.provisional && !view.state.hidden) {
                    val pinned = pin in view.state.pins
                    PinButton(pinned, stringResource(if (pinned) Res.string.browse_unpin else Res.string.browse_pin)) { view.toggle(pin) }
                }
            }
            if (view.state.hidden) {
                EmptyState(Icons.Default.Explore, stringResource(Res.string.distractions_explore_hidden))
            } else {
                SectionGrid(feed, route.source, route.section, section?.type, env, prefs, extensions, device, session::turnSfwOff)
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
            val gateHid = list?.let { LocalContentGate.current.emptiedBy(it, { r -> r.gateSource }, { r -> r.item.contentRating }, { r -> r.item.creator?.id }) }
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
