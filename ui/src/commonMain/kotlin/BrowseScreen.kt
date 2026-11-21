package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.ListEnd
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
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
import io.gitlab.marcosfariasdev.tyba.core.library.FEED_SEARCH_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.parseFeedSearch
import io.gitlab.marcosfariasdev.tyba.core.library.parseSearchKey
import io.gitlab.marcosfariasdev.tyba.core.library.searchSession
import io.gitlab.marcosfariasdev.tyba.core.library.suggestionsSession
import io.gitlab.marcosfariasdev.tyba.core.library.removeSearch
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.searching
import io.gitlab.marcosfariasdev.tyba.core.library.view
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Browse's UI state, owned by App so it outlives the Browse destination: back from a channel, playlist or video shows the same query, results and scroll. */
internal class BrowseSession(private val library: Library, val scope: CoroutineScope) {
    var query by mutableStateOf("")
    /** The term the Feed filters on, set by a `<trigger>loc term` submit; [feedText] is the field text that set it. */
    var feedQuery by mutableStateOf("")
        private set
    private var feedText = ""
    /** Bumped to ask the desktop header field for focus. */
    var focusTick by mutableStateOf(0)
        private set
    val sources = SearchScope()
    val grid = LazyGridState()
    val exploreGrid = LazyGridState()
    val search = library.searchSession(scope)
    val explore = library.exploreSession(scope)
    val suggestions = library.suggestionsSession(scope)
    /** The suggestion row the arrow keys moved to (past searches, then the sources'); -1: none, Enter searches the typed text. */
    var highlighted by mutableStateOf(-1)

    /** Typing in either field: a `<trigger><key> ` prefix scopes the search to that source and leaves the rest as text. */
    fun onType(text: String, trigger: String, keys: Map<String, String>, searchable: List<String>): String {
        var out = text
        // why: the Feed key is applied on submit, not typed away like a source's
        if (parseFeedSearch(text, trigger, keys) != null) {
            query = text
            closeSuggestions()
            return text
        }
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
        sources.panelOpen = true
        suggestions.onQuery(query, sources.effective(searchable))
    }

    /** Back to Explore: an empty query shows the feeds, not stale results. The scope stays. [keepOpen]: the field still has focus, so past searches stay offered. */
    fun clear(keepOpen: Boolean = false) {
        sources.panelOpen = keepOpen
        query = ""
        search.clear()
        if (!keepOpen) closeSuggestions()
    }

    fun closeSuggestions() {
        sources.panelOpen = false
        highlighted = -1
        suggestions.clear()
    }

    /** [text] from either field: `<trigger>loc term` filters the Feed ([openFeed] shows it); anything else goes to [search]. */
    fun submitText(text: String, trigger: String, keys: Map<String, String>, openFeed: () -> Unit, search: (String) -> Unit) {
        val term = parseFeedSearch(text, trigger, keys) ?: return search(text)
        feedQuery = term
        feedText = text
        query = text
        closeSuggestions()
        openFeed()
    }

    /** The Feed's Clear: drops its filter and the field text that set it. */
    fun clearFeedSearch() {
        feedQuery = ""
        if (query == feedText) query = ""
    }

    /** The Feed's search button: the field holds "<trigger>loc " ready to type after; [focus] also focuses the header field (desktop). */
    fun startFeedSearch(trigger: String, keys: Map<String, String>, focus: Boolean) {
        query = "$trigger${keys.getValue(FEED_SEARCH_SOURCE)} "
        if (focus) focusTick++
    }

    /** A search for [q] from either field. */
    fun submit(q: String) {
        query = q
        scope.launch { grid.scrollToItem(0) }
        search.submit(q)
        closeSuggestions()
    }

    fun forget(q: String) {
        scope.launch { library.removeSearch(q) }
    }

    /** Up and Down move through the offered rows, Enter on one searches it with [pick]; true when the key was used. */
    fun suggestionKey(e: KeyEvent, pick: (String) -> Unit): Boolean {
        if (e.type != KeyEventType.KeyDown || !sources.panelOpen) return false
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
    val query = session.query
    val st by session.search.state.collectAsState()
    val searchEnd by session.search.end.collectAsState()
    var subscribeTo by remember { mutableStateOf<Pair<String, CreatorRef>?>(null) }
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val shell = LocalShell.current
    ScrollToTopOnReselect(Routes.BROWSE, session.grid)

    val ss = rememberSearchSources(library)
    val keys = ss.sources.map { it.key }
    fun go(q: String) = session.submitText(q, ss.trigger, ss.keys, { shell.nav.select(Destination.Feed) }, session::submit)

    LaunchedEffect(session.sources.picked, keys) { session.search.setScope(session.sources.effective(keys)) }

    val explore = rememberExplore(session.explore, session.exploreGrid, feedable, session.sources)
    val exploreHidden = session.explore.state.collectAsState().value?.hidden == true
    val exploreBar = explore?.takeIf { it.hasBar && searchable.isNotEmpty() }
    val view = st.view(exploreHidden)
    val searching = view.searching
    var fieldBounds by remember { mutableStateOf<IntRect?>(null) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    DisposableEffect(Unit) { onDispose { session.closeSuggestions() } }
    // why: on a phone the bar sits under the search field; from rail width it shares the app bar's row
    val barInAppBar = shell.topNav || shell.rail
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        Column(Modifier.fillMaxSize()) {
            AppBar(
                stringResource(Res.string.nav_browse),
                filters = if (exploreBar != null && barInAppBar) ({ ExploreBar(exploreBar, icons, searching = searching, onLeaveSearch = session::clear) }) else null,
            ) {
                if (searchable.isNotEmpty()) LayoutAction(library, LayoutScreen.BROWSE, density, width)
            }
            if (installed == null) return@Column
            if (searchable.isEmpty()) {
                EmptyState(
                    Icons.Default.Explore, stringResource(Res.string.browse_no_extensions),
                    actionLabel = stringResource(Res.string.browse_open_extensions), onAction = { shell.nav.openSettings(SettingsCategory.EXTENSIONS) },
                )
                return@Column
            }
            // why: the same pill as the desktop header's search, so the field reads alike on every form factor
            if (!shell.topNav) TextField(
                query,
                { val text = session.onType(it, ss.trigger, ss.keys, keys); if (text.isBlank() && !st.loading) session.clear(keepOpen = true) },
                Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).widthIn(max = Sizes.formMax).fillMaxWidth()
                    .trackBounds { fieldBounds = it }.onFocusChanged { if (it.isFocused && !focused) session.offer(keys); focused = it.isFocused }.onPreviewKeyEvent {
                        val escape = it.type == KeyEventType.KeyDown && it.key == Key.Escape && focused
                        if (escape) { session.closeSuggestions(); focusManager.clearFocus() }
                        escape || session.suggestionKey(it, ::go)
                    },
                placeholder = { Text(stringResource(Res.string.browse_hint_all)) },
                leadingIcon = {
                    SearchScopeLead(session.sources, ss.sources, ss.icons, ss.names, query.isNotEmpty()) {
                        Icon(Icons.Default.Search, stringResource(Res.string.browse_search), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                trailingIcon = if (query.isEmpty()) null else ({ IconAction(Icons.Default.Delete, stringResource(Res.string.search_clear), { session.clear() }, tint = MaterialTheme.colorScheme.onSurfaceVariant) }),
                singleLine = true,
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { go(query.trim()) }),
            )
            if (!shell.topNav) SearchScopePanel(session, ss, fieldBounds, ::go)
            LoadingBar(st.loading)
            if (exploreBar != null && !barInAppBar) ExploreBar(exploreBar, icons, Modifier.padding(vertical = Spacing.xs), searching, session::clear)
            val all = st.results
            if (!searching) {
                if (view == BrowseView.EXPLORE_HIDDEN) EmptyState(Icons.Default.Search, stringResource(Res.string.distractions_explore_hidden))
                else ExplorePane(explore, session.exploreGrid, density?.let { GridLayout(it, width) }, subs, names, icons) { subscribeTo = it }
                return@Column
            }
            st.failed.forEach { (s, msg) ->
                Text(
                    stringResource(Res.string.browse_source_failed, names[s] ?: s, msg),
                    Modifier.padding(horizontal = Spacing.gutter),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                )
            }
            st.error?.let { Text(stringResource(Res.string.browse_failed, it), Modifier.padding(Spacing.gutter), color = MaterialTheme.colorScheme.error) }
            val list = all
            val channels = list?.let { searchChannels(it, subs, st.searched) }.orEmpty()
            var channelsOnly by remember(st.searched) { mutableStateOf(false) }
            val layout = density?.let { GridLayout(it, width) }
            when {
                layout == null -> {}
                view == BrowseView.LOADING -> MediaGrid(layout) { loadingSkeletons(layout) }
                view == BrowseView.NO_RESULTS -> EmptyState(Icons.Default.Search, stringResource(Res.string.browse_no_results))
                list == null -> {}
                channelsOnly -> MediaGrid(layout) {
                    item(key = "channels-head", span = { GridItemSpan(maxLineSpan) }) {
                        Row(Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.sm, top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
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
) = items(list, key = { "${it.key}/${it.item.id}" }, contentType = { "item" }) { (source, item, sourceId) ->
    val key = sourceKey(source, sourceId)
    val player = LocalPlayerUi.current
    val creator = item.creator
    val subscribed = creator != null && subs.any { it.source == source && it.creatorId == creator.id }
    val play = remember(item, source, sourceId) { item.toPlayItem(source, sourceId) }
    MediaEntry(
        play, { player.open(play) }, layout,
        meta = metaLine(creator?.name, item.publishedAtMillis), compactMeta = creator?.name,
        actions = listOfNotNull(
            creator?.let {
                ItemAction(
                    stringResource(if (subscribed) Res.string.browse_subscribed else Res.string.browse_subscribe, it.name),
                    if (subscribed) Icons.Default.Check else Icons.Default.Add,
                    enabled = !subscribed,
                ) { onSubscribe(source to it) }
            },
        ),
        source = SourceBadge(names[key] ?: source, icons[key]),
        creatorAvatar = creator?.let { c -> CreatorAvatar(c.avatar ?: subs.firstOrNull { it.source == source && it.creatorId == c.id }?.avatar) },
    )
}
