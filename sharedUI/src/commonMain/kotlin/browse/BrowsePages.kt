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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.portraitArt
import io.gitlab.marcosfariasdev.tyba.sharedui.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.PushedRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.SubscribeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.count
import io.gitlab.marcosfariasdev.tyba.sharedui.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.icon
import io.gitlab.marcosfariasdev.tyba.sharedui.key
import io.gitlab.marcosfariasdev.tyba.sharedui.loadingSkeletons
import io.gitlab.marcosfariasdev.tyba.sharedui.pagedTail
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberBrowseSources
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberInstalled
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberSourceIcons
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_hint_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_no_results
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_pair
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_results_in
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sections
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_subscribed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_explore_hidden
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.explore_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.sharedui.title
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** One source's page over Browse (docs/library.md): its pinned sections as shelves, the rest as chips. [source] is the source key. */
@Serializable
internal data class BrowseSourceRoute(val source: String) : PushedRoute

/** One section's page over Browse: its paged grid, with a pin action. */
@Serializable
internal data class BrowseSectionRoute(val source: String, val section: String) : PushedRoute

/** "See all N" of a search: the full results of [query] in one source. */
@Serializable
internal data class BrowseResultsRoute(val source: String, val query: String) : PushedRoute

/** The Subscribe flow of a card's action: returns what opens it, and draws its dialog. */
@Composable
internal fun rememberSubscribe(library: Library): (Pair<String, CreatorRef>) -> Unit {
    var to by remember { mutableStateOf<Pair<String, CreatorRef>?>(null) }
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    to?.let { (source, creator) ->
        SubscribeDialog(library, source, creator, { to = null }) {
            scope.launch { notices.show(getString(Res.string.browse_subscribed, creator.name)) }
        }
    }
    return { to = it }
}

/** What the cards of a pushed Browse page need: the subscriptions, the sources' names and icons, the Browse layout. */
@Composable
internal fun rememberShelfEnv(library: Library, width: androidx.compose.ui.unit.Dp, onSubscribe: (Pair<String, CreatorRef>) -> Unit): ShelfEnv {
    val installed = rememberInstalled(library).orEmpty()
    val browse = rememberBrowseSources(library).orEmpty()
    val icons = rememberSourceIcons(library)
    val texts = LocalExtensionTexts.current
    // why: by source key; a plain extension id also resolves, for items listed without a source id
    val names = installed.associate { it.id to it.name } + browse.associate { it.key to texts.of(it.extensionId, it.name) }
    val subs by remember { library.subscriptions.all() }.collectAsState(emptyList())
    val density = rememberDensity(library.prefs, LayoutScreen.BROWSE)
    return ShelfEnv(width, subs, names, icons, density, onSubscribe)
}

@Composable
private fun SourcePageHeader(name: String, icon: ByteArray?, subtitle: String?, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs, vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nav_back), onBack)
        ExtensionIcon(name, icon, 40.dp)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A source's page: a search field that asks only this source, its header, then the pinned sections as shelves and the rest as chips. */
@Composable
internal fun BrowseSourceScreen(session: BrowseViewModel, route: BrowseSourceRoute, onBack: () -> Unit) {
    // why: the shared helpers below still read Library until their own features move
    val library = LocalPlayerUi.current.library
    val browse = rememberBrowseSources(library).orEmpty()
    val source = browse.firstOrNull { it.key == route.source }
    val view = rememberCatalogView(session, browse.feedable())
    val icons = rememberSourceIcons(library)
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
        library,
        session,
        BrowsePlace.Source(route.source),
        if (searchable) listOf(route.source) else emptyList(),
        hint = stringResource(Res.string.browse_hint_source, name),
        where = name,
        title = name,
        header = { SourcePageHeader(name, icons[route.source], subtitle, onBack) },
    ) { env ->
        if (cat == null) {
            LoadingBar(true)
        } else {
            LoadingBar(view.provisional || (cat.sections == null && cat.error == null))
            SourcePageBody(view, cat, grid, env) { id -> shell.nav.openBrowseSection(BrowseSectionRoute(route.source, id)) }
        }
    }
}

/** A section's page: its feed as a paged grid, with a pin action in the bar. */
@Composable
internal fun BrowseSectionScreen(session: BrowseViewModel, route: BrowseSectionRoute, onBack: () -> Unit) {
    // why: the shared helpers below still read Library until their own features move
    val library = LocalPlayerUi.current.library
    val browse = rememberBrowseSources(library).orEmpty()
    val view = rememberCatalogView(session, browse.feedable())
    val texts = LocalExtensionTexts.current
    val feed = remember(session, route) { session.catalog.section(route.source, route.section) }
    val st by feed.state.collectAsState()
    val end by feed.end.collectAsState()
    val more by feed.more.collectAsState()
    val subscribe = rememberSubscribe(library)
    val shell = LocalShell.current
    val pin = ShelfPin(route.source, route.section)
    val section = view.state.sectionOf(pin)
    val ext = parseSourceKey(route.source).first
    val sourceName = browse.firstOrNull { it.key == route.source }?.let { texts.of(it.extensionId, it.name) } ?: route.source
    val title = (section?.title ?: view.labels[pin]?.title)?.let { texts.of(ext, it) } ?: ""
    val subtitle = section?.type?.let { stringResource(Res.string.browse_pair, sourceName, browseTypeName(it)) } ?: sourceName
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val env = rememberShelfEnv(library, width, subscribe)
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
                )
            }
            val layout = gridLayout(env.density, width)
            val gateHid = LocalContentGate.current.emptiedBy(st.items, { it.source }, { it.item.contentRating })
            when {
                view.state.hidden -> EmptyState(Icons.Default.Explore, stringResource(Res.string.distractions_explore_hidden))

                st.loading && st.loaded == 0 -> MediaGrid(layout) { loadingSkeletons(layout, portrait = section?.type?.portraitArt == true) }

                st.loaded == 0 && st.error == null -> EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_empty))

                gateHid != null -> GateOrEmpty(library, gateHid) {}

                else -> {
                    val shown = st.items.withoutHiddenSourced()
                    MediaGrid(layout, rememberLazyGridState()) {
                        sourcedItems(shown, layout, env, portrait = section?.type?.portraitArt == true, showSource = false)
                        pagedTail(feed, more, end, shown.size, layout, portrait = section?.type?.portraitArt == true)
                    }
                }
            }
        }
    }
}

/** "See all N": every result of a search in one source, paged. */
@Composable
internal fun BrowseResultsScreen(session: BrowseViewModel, route: BrowseResultsRoute, onBack: () -> Unit) {
    // why: the shared helpers below still read Library until their own features move
    val library = LocalPlayerUi.current.library
    val search = session.resultsSearch
    // why: the same page again (back from a card) keeps its results; another source or query starts over
    DisposableEffect(route) {
        if (session.resultsFor != route) {
            session.resultsFor = route
            search.clear()
            search.setScope(listOf(route.source))
            search.submit(route.query)
        } else {
            search.setScope(listOf(route.source))
        }
        onDispose {}
    }
    val st by search.state.collectAsState()
    val end by search.end.collectAsState()
    val more by search.more.collectAsState()
    val subscribe = rememberSubscribe(library)
    val shell = LocalShell.current
    val texts = LocalExtensionTexts.current
    val browse = rememberBrowseSources(library).orEmpty()
    val name = browse.firstOrNull { it.key == route.source }?.let { texts.of(it.extensionId, it.name) } ?: route.source
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val env = rememberShelfEnv(library, width, subscribe)
        Column(Modifier.fillMaxSize()) {
            AppBar(stringResource(Res.string.browse_results_in, route.query, name), onBack = onBack)
            LoadingBar(st.loading)
            st.error?.let {
                BrowseInlineError(
                    it,
                    sourceName = name,
                    onOpenSettings = { openExtensionSettings(shell, route.source) },
                    onRetry = { search.submit(route.query) },
                    tag = "results-error",
                )
            }
            val layout = gridLayout(env.density, width)
            val list = st.results
            val gateHid = list?.let { LocalContentGate.current.emptiedBy(it, { r -> r.source }, { r -> r.item.contentRating }) }
            when {
                list == null -> if (st.loading) MediaGrid(layout) { loadingSkeletons(layout) }

                list.isEmpty() && !st.loading -> EmptyState(Icons.Default.Explore, stringResource(Res.string.browse_no_results))

                gateHid != null -> GateOrEmpty(library, gateHid) {}

                else -> {
                    val shown = list.withoutHiddenSourced()
                    MediaGrid(layout, rememberLazyGridState()) {
                        sourcedItems(shown, layout, env, showSource = false)
                        pagedTail(search, more, end, shown.size, layout)
                    }
                }
            }
        }
    }
}
