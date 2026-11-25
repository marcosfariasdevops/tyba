package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import io.gitlab.marcosfariasdev.tyba.core.library.ListEnd
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.core.library.BrowseView
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.core.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.exploreSession
import io.gitlab.marcosfariasdev.tyba.core.library.parseSearchKey
import io.gitlab.marcosfariasdev.tyba.core.library.searchSession
import io.gitlab.marcosfariasdev.tyba.core.library.suggestionsSession
import io.gitlab.marcosfariasdev.tyba.core.library.removeSearch
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.searching
import io.gitlab.marcosfariasdev.tyba.core.library.view
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import androidx.compose.material.icons.filled.Link
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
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
    val sources = SearchScope()
    val grid = LazyGridState()
    val exploreGrid = LazyGridState()
    val search = library.searchSession(scope)
    val explore = library.exploreSession(scope)
    val suggestions = library.suggestionsSession(scope)
    /** Counts Ctrl+K presses; each one opens Browse's field and focuses it. */
    var focusRequests by mutableStateOf(0)
        private set

    fun requestFocus() { focusRequests++ }

    /** The suggestion row the arrow keys moved to (past searches, then the sources'); -1: none, Enter searches the typed text. */
    var highlighted by mutableStateOf(-1)

    /** Typing in either field: a `<trigger><key> ` prefix scopes the search to that source and leaves the rest as text. */
    fun onType(text: String, trigger: String, keys: Map<String, String>, searchable: List<String>): String {
        var out = text
        if (searchable.size > 1) parseSearchKey(text, trigger, keys)?.takeIf { it.first in searchable }?.let { (source, rest) ->
            sources.picked = setOf(source)
            out = rest
        }
        query = out
        offer(searchable)
        return out
    }

    /** The field gained focus or its text changed: offer past searches and the sources' suggestions for [query]. */
    fun offer(searchable: List<String>) {
        highlighted = -1
        suggestions.onQuery(query, sources.effective(searchable))
    }

    /** Back to Explore: an empty query shows the feeds, not stale results. The scope stays. [keepOffers]: the search is still open, so past searches stay offered. */
    fun clear(keepOffers: Boolean = false) {
        ProtoBrowse.query = null
        query = ""
        submitted = ""
        search.clear()
        if (!keepOffers) closeSuggestions()
    }

    fun closeSuggestions() {
        highlighted = -1
        suggestions.clear()
    }

    /** A search for [q] from either field. */
    fun submit(q: String) {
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
            Key.DirectionDown -> { highlighted = (highlighted + 1).coerceAtMost(rows.lastIndex); true }
            Key.DirectionUp -> { highlighted = (highlighted - 1).coerceAtLeast(-1); true }
            Key.Enter, Key.NumPadEnter -> rows.getOrNull(highlighted)?.let { pick(it); true } ?: false
            else -> false
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun BrowseScreen(library: Library, session: BrowseSession) {
    // why: null until loaded, so the first frame is not "install an extension"
    val installed by remember { library.installedExtensions() }.collectAsState(null)
    val browse = rememberBrowseSources(library).orEmpty()
    val searchable = browse.filter { Capability.SEARCH in it.capabilities }
    val feedable = browse.filter { Capability.FEED in it.capabilities }
    val icons = rememberSourceIcons(library)
    val texts = LocalExtensionTexts.current
    // why: by source key; a plain extension id also resolves, for items listed without a source id
    val names = installed.orEmpty().associate { it.id to it.name } + browse.associate { it.key to texts.of(it.extensionId, it.name) }
    val subs by remember { library.subscriptions.all() }.collectAsState(emptyList())
    val density by remember { library.density(LayoutScreen.BROWSE) }.collectAsState(null)
    val st by session.search.state.collectAsState()
    val searchEnd by session.search.end.collectAsState()
    var subscribeTo by remember { mutableStateOf<Pair<String, CreatorRef>?>(null) }
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val shell = LocalShell.current
    ScrollToTopOnReselect(Routes.BROWSE, session.grid)

    val ss = rememberSearchSources(library)
    val keys = ss.sources.map { it.key }
    fun go(q: String) { if (q.isNotBlank()) { ProtoBrowse.query = q; ProtoBrowse.openResults = null; ProtoBrowse.resultSource = null; session.closeSuggestions() } }

    LaunchedEffect(session.sources.picked, keys) { session.search.setScope(session.sources.effective(keys)) }

    val explore = rememberExplore(session.explore, session.exploreGrid, feedable, session.sources)
    val exploreHidden = session.explore.state.collectAsState().value?.hidden == true
    val exploreBar = explore?.takeIf { it.hasBar && searchable.isNotEmpty() }
    val view = st.view(exploreHidden)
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
        Column(Modifier.fillMaxSize()) {
            if (installed == null || searchable.isEmpty()) AppBar(stringResource(Res.string.nav_browse))
            else {
                BrowseSearchBar(
                    session, ss, bar,
                    onQuery = { val text = session.onType(it, ss.trigger, ss.keys, keys); if (text.isBlank() && !st.loading) session.clear(keepOffers = true) },
                    onSubmit = ::go,
                ) { ProtoManageAction(); ViewAction(library, LayoutScreen.BROWSE, density, width) }
                if (exploreBar != null && searching) ExploreBar(exploreBar, icons, Modifier.padding(vertical = Spacing.xs), searching, session::clear)
            }
            if (installed == null) return@Column
            if (searchable.isEmpty()) {
                EmptyState(
                    Icons.Default.Explore, stringResource(Res.string.browse_no_extensions),
                    actionLabel = stringResource(Res.string.browse_open_extensions), onAction = { shell.nav.openSettings(SettingsCategory.EXTENSIONS) },
                )
                return@Column
            }
            LoadingBar(st.loading)
            val all = st.results
            if (!searching) {
                ProtoExplore(width); return@Column
                if (view == BrowseView.EXPLORE_HIDDEN) EmptyState(Icons.Default.Search, stringResource(Res.string.distractions_explore_hidden))
                else ExplorePane(explore, session.exploreGrid, density?.let { gridLayout(it, width) }, subs, names, icons) { subscribeTo = it }
                return@Column
            }
            st.failed.forEach { (s, msg) ->
                Text(
                    stringResource(Res.string.browse_source_failed, names[s] ?: s, msg),
                    Modifier.padding(horizontal = margin),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                )
            }
            st.error?.let { Text(stringResource(Res.string.browse_failed, it), Modifier.padding(margin), color = MaterialTheme.colorScheme.error) }
            val list = all
            val channels = list?.let { searchChannels(it, subs, st.searched, session.sources.effective(keys)) }.orEmpty()
            var channelsOnly by remember(st.searched) { mutableStateOf(false) }
            val layout = density?.let { gridLayout(it, width) }
            // why: loading more pages also sets loading, so the indicator shows only for a pull
            var pulled by remember { mutableStateOf(false) }
            LaunchedEffect(st.loading) { if (!st.loading) pulled = false }
            RefreshBox(pulled && st.loading, { pulled = true; session.submit(st.searched) }) {
                when {
                    layout == null -> {}
                    view == BrowseView.LOADING -> MediaGrid(layout) { loadingSkeletons(layout) }
                    view == BrowseView.NO_RESULTS -> EmptyState(Icons.Default.Search, stringResource(Res.string.browse_no_results))
                    list == null -> {}
                    channelsOnly -> MediaGrid(layout) {
                        item(key = "channels-head", span = { GridItemSpan(maxLineSpan) }) {
                            Row(Modifier.fillMaxWidth().padding(start = margin, end = Spacing.sm, top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(Res.string.search_channels_count, channels.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                TextButton({ channelsOnly = false }) { Text(stringResource(Res.string.search_channels_back)) }
                            }
                        }
                        items(channels, key = { "ch/${it.source}/${it.creatorId}" }) { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ChannelBubble(it, 88.dp) } }
                    }
                    else -> MediaGrid(layout, session.grid) {
                        if (channels.isNotEmpty()) item(key = "channels", span = { GridItemSpan(maxLineSpan) }, contentType = "channels") {
                            ChannelStrip(channels) { channelsOnly = true }
                        }
                        sourcedItems(list, layout, subs, names, icons) { subscribeTo = it }
                        if (st.loading) moreSkeletons(layout)
                        else if (searchEnd != ListEnd.NONE) pagedFooter(session.search)
                    }
                }
            }
        }
        ProtoBrowseSwitcher(Modifier.align(Alignment.BottomCenter))
    }
    }
    subscribeTo?.let { (source, creator) ->
        SubscribeDialog(library, source, creator, { subscribeTo = null }) {
            scope.launch { notices.show(getString(Res.string.browse_subscribed, creator.name)) }
        }
    }
}

/** Search results and Explore feeds: one card per item, with a Subscribe action for its channel. */
internal fun LazyGridScope.sourcedItems(
    list: List<SourcedItem>, layout: GridLayout, subs: List<Subscription>, names: Map<String, String>, icons: Map<String, ByteArray>,
    onSubscribe: (Pair<String, CreatorRef>) -> Unit,
) = items(list, key = { "${it.key}/${it.item.id}" }, contentType = { "item" }) { sourced ->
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
        source = SourceBadge(names[key] ?: source, icons[key]),
        creatorAvatar = creator?.let { c -> CreatorAvatar(c.avatar ?: subs.firstOrNull { it.source == source && it.creatorId == c.id }?.avatar) },
    )
    if (linking && seriesMember != null) AddToMediaLinkPicker(player.library, seriesMember) { linking = false }
}
