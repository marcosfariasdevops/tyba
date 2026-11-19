package io.gitlab.marcosfariasdev.tyba.ui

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
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.installedExtensions
import io.gitlab.marcosfariasdev.tyba.core.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.SearchCache
import io.gitlab.marcosfariasdev.tyba.core.library.SearchPage
import io.gitlab.marcosfariasdev.tyba.core.library.parseSearchKey
import io.gitlab.marcosfariasdev.tyba.core.library.searchScoped
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Browse's search, owned by App so it outlives the Browse destination: back from a channel, playlist or video shows the same query, results and scroll. */
internal class SearchSession(val scope: CoroutineScope, now: () -> Long) {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<SourcedItem>?>(null)
    var cursors by mutableStateOf<Map<String, String>>(emptyMap())
    var failed by mutableStateOf<Map<String, String>>(emptyMap())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var searched by mutableStateOf("")
    val sources = SearchScope()
    val cache = SearchCache(now)
    /** The scope the shown results were fetched for. */
    var ranScope by mutableStateOf<Set<String>>(emptySet())
    private var generation = 0
    val grid = LazyGridState()
    val explore = ExploreSession(scope)

    /** A launch calls this first and drops its result when [isCurrent] turns false. */
    fun begin(): Int = ++generation
    fun isCurrent(gen: Int) = gen == generation

    /** Typing in either field: a `<trigger><key> ` prefix scopes the search to that source and leaves the rest as text. */
    fun onType(text: String, trigger: String, keys: Map<String, String>, searchable: List<String>): String {
        var out = text
        if (searchable.size > 1) parseSearchKey(text, trigger, keys)?.takeIf { it.first in searchable }?.let { (source, rest) ->
            sources.picked = setOf(source)
            out = rest
        }
        query = out
        sources.panelOpen = out.isNotEmpty()
        return out
    }

    /** Back to Explore: an empty query shows the feeds, not stale results. The scope stays. */
    fun clear() {
        begin()
        loading = false
        sources.panelOpen = false
        query = ""
        searched = ""
        results = null
        cursors = emptyMap()
        failed = emptyMap()
        error = null
    }
}

@Composable
internal fun BrowseScreen(library: Library, session: SearchSession) {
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
    var query by session::query
    var results by session::results
    var cursors by session::cursors
    var failed by session::failed
    var loading by session::loading
    var error by session::error
    var searched by session::searched
    var subscribeTo by remember { mutableStateOf<Pair<String, CreatorRef>?>(null) }
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val shell = LocalShell.current
    ScrollToTopOnReselect(Routes.BROWSE, session.grid)

    val ss = rememberSearchSources(library)
    val keys = ss.sources.map { it.key }

    /** [asked]: how many sources this round queried; the error shows only when all of them failed and nothing is left to show. */
    fun apply(page: SearchPage, asked: Int) {
        results = page.items
        cursors = page.cursors
        if (page.items.isEmpty() && asked > 0 && page.failed.size >= asked) {
            error = page.failed.values.joinToString("; ")
            failed = emptyMap()
        } else failed = page.failed
    }

    fun fetch(sources: List<String>, more: Boolean, asked: Int, gen: Int) = session.scope.launch {
        try {
            val page = library.searchScoped(session.cache, searched, sources, more)
            if (session.isCurrent(gen)) apply(page, asked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (session.isCurrent(gen)) error = e.message ?: e::class.simpleName
        } finally {
            if (session.isCurrent(gen)) loading = false
        }
    }

    fun run(more: Boolean) {
        if (searchable.isEmpty() || loading || query.isBlank()) return
        val sources = session.sources.effective(keys)
        val asked = if (more) sources.count { it in cursors } else sources.count { !session.cache.isFresh(query.trim(), it) }
        if (!more) {
            searched = query.trim()
            results = null
            cursors = emptyMap()
            failed = emptyMap()
            session.ranScope = sources.toSet()
            session.scope.launch { session.grid.scrollToItem(0) }
        }
        // why: set before the next frame, so the skeletons show at once and not "use the search field" first
        loading = true
        error = null
        session.sources.panelOpen = false
        fetch(sources, more, asked, session.begin())
    }

    // why: removing a source filters what is shown; adding one fetches only that source (the rest come from the cache)
    LaunchedEffect(session.sources.picked, keys) {
        val now = session.sources.effective(keys).toSet()
        val shown = results != null || error != null || loading
        if (!shown || searched.isEmpty() || now == session.ranScope) { if (!shown) session.ranScope = now; return@LaunchedEffect }
        val had = if (results == null) emptySet() else session.ranScope
        session.ranScope = now
        if (had.any { it !in now }) {
            results = results?.filter { it.key in now }
            cursors = cursors.filterKeys { it in now }
            failed = failed.filterKeys { it in now }
        }
        val added = now - had
        if (added.isEmpty()) return@LaunchedEffect
        val stale = keys.filter { it in added && !session.cache.isFresh(searched, it) }
        if (stale.isNotEmpty()) loading = true
        error = null
        fetch(keys.filter { it in now }, false, stale.size, session.begin())
    }

    LaunchedEffect(shell.pendingSearch, searchable.isNotEmpty()) {
        val q = shell.pendingSearch ?: return@LaunchedEffect
        if (searchable.isEmpty()) return@LaunchedEffect
        shell.pendingSearch = null
        query = q
        results = null
        cursors = emptyMap()
        failed = emptyMap()
        run(more = false)
    }

    val explore = rememberExplore(library, session.explore, feedable, session.sources)
    val exploreBar = explore?.takeIf { it.hasBar && searchable.isNotEmpty() }
    val searching = results != null || loading || error != null
    var fieldBounds by remember { mutableStateOf<IntRect?>(null) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    DisposableEffect(Unit) { onDispose { session.sources.panelOpen = false } }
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
                    actionLabel = stringResource(Res.string.browse_open_extensions), onAction = { shell.openSettings(SettingsCategory.EXTENSIONS) },
                )
                return@Column
            }
            // why: the same pill as the desktop header's search, so the field reads alike on every form factor
            if (!shell.topNav) TextField(
                query,
                { val text = session.onType(it, ss.trigger, ss.keys, keys); if (text.isBlank() && !loading) session.clear() },
                Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).widthIn(max = Sizes.formMax).fillMaxWidth()
                    .trackBounds { fieldBounds = it }.onFocusChanged { focused = it.isFocused }.onPreviewKeyEvent {
                        val escape = it.type == KeyEventType.KeyDown && it.key == Key.Escape && focused
                        if (escape) { session.sources.panelOpen = false; focusManager.clearFocus() }
                        escape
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
                keyboardActions = KeyboardActions(onSearch = { run(more = false) }),
            )
            if (!shell.topNav) SearchScopePanel(session.sources, ss.sources, ss.icons, ss.names, fieldBounds, query, ss.trigger, ss.keys)
            LoadingBar(loading)
            if (exploreBar != null && !barInAppBar) ExploreBar(exploreBar, icons, Modifier.padding(vertical = Spacing.xs), searching, session::clear)
            val all = results
            if (all == null && !loading && error == null) {
                ExplorePane(explore, session.explore, density?.let { GridLayout(it, width) }, subs, names, icons) { subscribeTo = it }
                return@Column
            }
            failed.forEach { (s, msg) ->
                Text(
                    stringResource(Res.string.browse_source_failed, names[s] ?: s, msg),
                    Modifier.padding(horizontal = Spacing.gutter),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                )
            }
            error?.let { Text(stringResource(Res.string.browse_failed, it), Modifier.padding(Spacing.gutter), color = MaterialTheme.colorScheme.error) }
            val list = all
            val channels = list?.let { searchChannels(it, subs, searched) }.orEmpty()
            var channelsOnly by remember(searched) { mutableStateOf(false) }
            val layout = density?.let { GridLayout(it, width) }
            when {
                layout == null -> {}
                list == null -> if (loading) MediaGrid(layout) { loadingSkeletons(layout) }
                list.isEmpty() && !loading && error == null -> EmptyState(Icons.Default.Search, stringResource(Res.string.browse_no_results))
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
                    if (loading) moreSkeletons(layout)
                    else if (cursors.isNotEmpty()) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                        TextButton({ run(more = true) }, Modifier.fillMaxWidth().padding(Spacing.sm)) { Text(stringResource(Res.string.browse_load_more)) }
                    }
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
    )
}
