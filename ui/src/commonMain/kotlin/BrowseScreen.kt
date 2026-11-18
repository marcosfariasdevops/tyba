package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.core.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.density
import io.gitlab.marcosfariasdev.tyba.core.library.searchAll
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
internal class SearchSession(val scope: CoroutineScope) {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<SourcedItem>?>(null)
    var cursors by mutableStateOf<Map<String, String>>(emptyMap())
    var failed by mutableStateOf<Map<String, String>>(emptyMap())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var filter by mutableStateOf<String?>(null)
    var searched by mutableStateOf("")
    val grid = LazyGridState()
    val explore = ExploreSession(scope)

    /** Back to Explore: an empty query shows the feeds, not stale results. */
    fun clear() {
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
    val installed by remember { library.db.extensions().observeInstalled() }.collectAsState(null)
    val browse = rememberBrowseSources(library).orEmpty()
    val searchable = browse.filter { Capability.SEARCH in it.capabilities }
    val feedable = browse.filter { Capability.FEED in it.capabilities }
    val icons = rememberSourceIcons(library)
    val texts = LocalExtensionTexts.current
    // why: by source key; a plain extension id also resolves, for items listed without a source id
    val names = installed.orEmpty().associate { it.id to it.name } + browse.associate { it.key to texts.of(it.extensionId, it.name) }
    val subs by remember { library.db.subscriptions().observe() }.collectAsState(emptyList())
    val density by remember { library.density(LayoutScreen.BROWSE) }.collectAsState(null)
    var query by session::query
    var results by session::results
    var cursors by session::cursors
    var failed by session::failed
    var loading by session::loading
    var error by session::error
    var filter by session::filter
    var searched by session::searched
    var subscribeTo by remember { mutableStateOf<Pair<String, CreatorRef>?>(null) }
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val shell = LocalShell.current
    ScrollToTopOnReselect(Routes.BROWSE, session.grid)

    fun run(more: Boolean) {
        if (searchable.isEmpty() || loading || query.isBlank()) return
        val sources = searchable.map { it.key }
        val asked = if (more) sources.count { it in cursors } else sources.size
        if (!more) {
            filter = null
            searched = query.trim()
            results = null
        }
        // why: set before the next frame, so the skeletons show at once and not "use the search field" first
        loading = true
        error = null
        if (!more) session.scope.launch { session.grid.scrollToItem(0) }
        session.scope.launch {
            try {
                val page = library.searchAll(searched, sources, if (more) cursors else null)
                results = if (more) (results.orEmpty() + page.items).distinctBy { it.key to it.item.id } else page.items
                cursors = page.cursors
                if (page.failed.size >= asked) {
                    error = page.failed.values.joinToString("; ")
                    failed = emptyMap()
                } else failed = page.failed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: e::class.simpleName
            } finally {
                loading = false
            }
        }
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

    val explore = rememberExplore(library, session.explore, feedable)
    val exploreBar = explore?.takeIf { it.hasBar && results == null && !loading && error == null && searchable.isNotEmpty() }
    // why: on a phone the bar sits under the search field; from rail width it shares the app bar's row
    val barInAppBar = shell.topNav || shell.rail
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        Column(Modifier.fillMaxSize()) {
            AppBar(
                stringResource(Res.string.nav_browse),
                filters = if (exploreBar != null && barInAppBar) ({ ExploreBar(exploreBar, icons) }) else null,
            ) {
                if (results != null || loading || error != null) IconAction(Icons.Default.Close, stringResource(Res.string.browse_back_to_explore), session::clear)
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
                { query = it; if (it.isBlank() && !loading) session.clear() },
                Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).widthIn(max = Sizes.formMax).fillMaxWidth(),
                placeholder = { Text(stringResource(Res.string.browse_hint_all)) },
                leadingIcon = { IconAction(Icons.Default.Search, stringResource(Res.string.browse_search), { run(more = false) }) },
                trailingIcon = if (query.isEmpty()) null else ({ IconAction(Icons.Default.Close, stringResource(Res.string.browse_back_to_explore), session::clear) }),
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
            LoadingBar(loading)
            val all = results
            if (all == null && !loading && error == null) {
                if (exploreBar != null && !barInAppBar) ExploreBar(exploreBar, icons, Modifier.padding(vertical = Spacing.xs))
                ExplorePane(explore, session.explore, density?.let { GridLayout(it, width) }, subs, names, icons) { subscribeTo = it }
                return@Column
            }
            // why: the chip rows' space is held while the first page loads, so the results fill the skeletons without moving
            if (all == null && loading) {
                if (searchable.size > 1) ChipBarSkeleton(Modifier.padding(vertical = Spacing.xs))
                ChipBarSkeleton(Modifier.padding(vertical = Spacing.xs))
            }
            if (searchable.size > 1 && !all.isNullOrEmpty()) ChipRow(Modifier.padding(vertical = Spacing.xs)) {
                FilterChip(filter == null, { filter = null }, { Text(stringResource(Res.string.browse_all)) })
                searchable.forEach { e ->
                    val name = names.getValue(e.key)
                    FilterChip(filter == e.key, { filter = e.key }, { Text(name) }, leadingIcon = { ExtensionIcon(name, icons[e.key], FilterChipDefaults.IconSize) })
                }
            }
            failed.forEach { (s, msg) ->
                Text(
                    stringResource(Res.string.browse_source_failed, names[s] ?: s, msg),
                    Modifier.padding(horizontal = Spacing.gutter),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                )
            }
            error?.let { Text(stringResource(Res.string.browse_failed, it), Modifier.padding(Spacing.gutter), color = MaterialTheme.colorScheme.error) }
            val list = all?.filter { filter == null || it.key == filter }
            if (list != null) ChannelChips(list, subs, searched, filter)
            val layout = density?.let { GridLayout(it, width) }
            when {
                layout == null -> {}
                list == null -> if (loading) MediaGrid(layout) { loadingSkeletons(layout) }
                list.isEmpty() && !loading && error == null -> EmptyState(Icons.Default.Search, stringResource(Res.string.browse_no_results))
                else -> MediaGrid(layout, session.grid) {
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

@Composable
private fun ChannelChips(items: List<SourcedItem>, subs: List<Subscription>, query: String, filter: String?) {
    val shell = LocalShell.current
    val matchingSubs = if (query.isEmpty()) emptyList() else subs
        .filter { (filter == null || it.source == parseSourceKey(filter).first) && it.name.contains(query, ignoreCase = true) }
        .map { ChannelRoute(it.source, it.creatorId, it.name, it.avatar) }
    val resultCreators = items.mapNotNull { (s, item, _) -> item.creator?.let { ChannelRoute(s, it.id, it.name, it.avatar) } }
    val channels = (matchingSubs + resultCreators).distinctBy { it.source to it.creatorId }.take(20)
    if (channels.isEmpty()) return
    val label = stringResource(Res.string.browse_channels)
    ChipRow(Modifier.padding(vertical = Spacing.xs).semantics { contentDescription = label }) {
        channels.forEach { r ->
            val name = r.name ?: r.creatorId
            AssistChip({ shell.openChannel(r) }, { Text(name) }, leadingIcon = { Avatar(name, r.avatar, 24.dp) })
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
