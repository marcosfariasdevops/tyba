package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.download.archiveCardDone
import io.gitlab.marcosfariasdev.tyba.core.download.key
import io.gitlab.marcosfariasdev.tyba.core.download.setArchiveCardDone
import io.gitlab.marcosfariasdev.tyba.core.download.setArchiveEnabled
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.core.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.feed
import io.gitlab.marcosfariasdev.tyba.core.library.feedColumns
import io.gitlab.marcosfariasdev.tyba.core.library.feedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.groupByDay
import io.gitlab.marcosfariasdev.tyba.core.library.refresh
import io.gitlab.marcosfariasdev.tyba.core.library.setFeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.watched
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private var refreshedOnStart = false

internal fun typeLabel(t: ContentType): StringResource = when (t) {
    ContentType.VIDEO -> Res.string.feed_type_video
    ContentType.LIVE -> Res.string.feed_type_live
    ContentType.PODCAST -> Res.string.feed_type_podcast
}

private fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v

internal fun duration(s: Long): String {
    val h = s / 3600
    val m = s / 60 % 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@Suppress("UNCHECKED_CAST")
private val FeedFilterSaver = listSaver<FeedFilter, Any?>(
    save = { listOf(it.groupId, it.types.map(ContentType::name), it.sources.toList()) },
    restore = { FeedFilter(it[0] as Long?, (it[1] as List<String>).map(ContentType::valueOf).toSet(), (it[2] as List<String>).toSet()) },
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedScreen(library: Library, onOpenLibrary: () -> Unit) {
    var filter by rememberSaveable(stateSaver = FeedFilterSaver) { mutableStateOf(FeedFilter()) }
    // why: null until the first query answers, so the first frame is a skeleton and not "nothing here"
    val items by remember(filter) { library.feed(filter) }.collectAsState(null)
    val density by remember { library.feedDensity() }.collectAsState(null)
    val groups by remember { library.db.groups().observe() }.collectAsState(null)
    val subs by remember { library.db.subscriptions().observe() }.collectAsState(null)
    val installed by remember { library.db.extensions().observeInstalled() }.collectAsState(emptyList())
    val watched by remember { library.watched() }.collectAsState(emptyMap())
    val player = LocalPlayerUi.current
    val allDownloads by remember { player.downloads.downloads() }.collectAsState(emptyList())
    val downloaded = remember(allDownloads) { allDownloads.filter { it.status == DownloadStatus.DONE }.map { it.key }.toSet() }
    val cardDone by remember { library.archiveCardDone() }.collectAsState(true)
    var refreshing by remember { mutableStateOf(false) }
    var sourceSheet by remember { mutableStateOf(false) }
    var layoutMenu by remember { mutableStateOf(false) }
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()

    // why: only once the groups are loaded, or a restored selection would be dropped on the first frame
    groups?.let { g -> if (filter.groupId != null && g.none { it.id == filter.groupId }) filter = filter.copy(groupId = null) }

    fun refresh() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            try {
                val r = library.refresh()
                if (r.failed.isNotEmpty()) notices.show(getString(Res.string.feed_failed, r.failed.size))
                if (r.noExtension > 0) notices.show(getString(Res.string.feed_no_extension, r.noExtension))
            } finally {
                refreshing = false
            }
        }
    }
    LaunchedEffect(Unit) {
        if (!refreshedOnStart) {
            refreshedOnStart = true
            refresh()
        }
    }

    val sources = subs.orEmpty().map { it.source }.distinct()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        Column(Modifier.fillMaxSize()) {
            AppBar(stringResource(Res.string.nav_feed)) {
                if (sources.size > 1) IconAction(
                    Icons.Default.FilterList, stringResource(Res.string.feed_filter), { sourceSheet = true },
                    tint = if (filter.sources.isNotEmpty()) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                )
                Box {
                    IconAction(
                        if (density == FeedDensity.LIST) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                        stringResource(Res.string.feed_layout), { layoutMenu = true },
                    )
                    LayoutMenu(layoutMenu, { layoutMenu = false }, density, width) { scope.launch { library.setFeedDensity(it) } }
                }
                // why: touch layouts refresh by pulling; a mouse cannot pull
                if (LocalDesktop.current) IconAction(Icons.Default.Refresh, stringResource(Res.string.feed_refresh), ::refresh, enabled = !refreshing)
            }
            if (!subs.isNullOrEmpty()) FilterBar(groups.orEmpty().map { it.id to it.name }, filter) { filter = it }
            if (!cardDone) ArchiveBanner(
                onEnable = { scope.launch { library.setArchiveEnabled(true); library.setArchiveCardDone() } },
                onLater = { scope.launch { library.setArchiveCardDone() } },
            )
            PullToRefreshBox(refreshing, ::refresh, Modifier.fillMaxSize()) {
                val current = items
                val d = density
                when {
                    current == null || d == null || subs == null -> if (d != null) FeedGrid(d, width) { items(12) { if (d == FeedDensity.LIST) SkeletonRow() else SkeletonCard() } }
                    current.isEmpty() && subs.orEmpty().isEmpty() ->
                        EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.feed_empty_no_subs), actionLabel = stringResource(Res.string.feed_empty_open_library), onAction = onOpenLibrary)
                    current.isEmpty() && filter != FeedFilter() ->
                        EmptyState(Icons.Default.FilterList, stringResource(Res.string.feed_empty_filtered), actionLabel = stringResource(Res.string.feed_clear_filters), onAction = { filter = FeedFilter() })
                    current.isEmpty() ->
                        EmptyState(Icons.Outlined.Subscriptions, stringResource(Res.string.feed_empty_no_items), actionLabel = stringResource(Res.string.feed_refresh), onAction = ::refresh)
                    else -> {
                        val zone = remember { ZoneId.systemDefault() }
                        val days = remember(current) { groupByDay(current, LocalDate.now(zone), zone) { it.publishedAtMillis ?: it.fetchedAtMillis } }
                        val list = d == FeedDensity.LIST
                        val columns = feedColumns(d, width.value.toInt())
                        // a card's artwork width: the grid's 8dp edge padding and the card's own 8dp inset on each side
                        val compact = !list && (width - Spacing.sm * 2) / columns - Spacing.sm * 2 < Sizes.compactCard
                        FeedGrid(d, width) {
                            days.forEach { (day, dayItems) ->
                                item(key = "day/$day", span = { GridItemSpan(maxLineSpan) }, contentType = "day") {
                                    SectionHeader(dayLabel(day), inset = if (list) Spacing.gutter else Spacing.sm)
                                }
                                items(dayItems, key = { "${it.source}/${it.itemId}" }, contentType = { "item" }) { item ->
                                    FeedEntry(item, watched["${item.source}/${item.itemId}"], "${item.source}/${item.itemId}" in downloaded, list, compact, large = columns == 1 && width >= Sizes.largeCard)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (sourceSheet) ModalBottomSheet({ sourceSheet = false }) {
        Column(Modifier.fillMaxWidth().padding(start = Spacing.gutter, end = Spacing.gutter, bottom = Spacing.xxl)) {
            Text(stringResource(Res.string.feed_filter_sources), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                sources.forEach { s ->
                    val label = if (s == RSS_SOURCE) stringResource(Res.string.feed_source_rss) else installed.firstOrNull { it.id == s }?.name ?: s
                    FilterChip(s in filter.sources, { filter = filter.copy(sources = filter.sources.toggle(s)) }, { Text(label) })
                }
            }
        }
    }
}

/** The feed's grid for [density]: cards sit 16dp apart with their artwork on the screen gutter; a single column is capped and centred. */
@Composable
private fun FeedGrid(density: FeedDensity, width: Dp, content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) {
    val columns = feedColumns(density, width.value.toInt())
    val side = when {
        density == FeedDensity.LIST -> 0.dp
        columns == 1 -> maxOf(Spacing.sm, (width - Sizes.singleCardMax) / 2 - Spacing.sm)
        else -> Spacing.sm
    }
    LazyVerticalGrid(GridCells.Fixed(columns), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = side, end = side, bottom = Spacing.lg), content = content)
}

@Composable
private fun FeedEntry(item: FeedItem, history: HistoryEntry?, downloaded: Boolean, list: Boolean, compact: Boolean, large: Boolean) {
    val player = LocalPlayerUi.current
    val play = remember(item) { item.toPlayItem() }
    val finished = history?.finished == true
    val progress = history?.let { watchProgress(it.finished, it.positionMillis, it.durationMillis) }
    if (list) {
        MediaRow(play, { player.open(play) }, meta = metaLine(item.creatorName, item.publishedAtMillis), progress = progress, watched = finished, downloaded = downloaded)
    } else {
        MediaCard(
            play, { player.open(play) },
            meta = if (compact) item.creatorName else metaLine(item.creatorName, item.publishedAtMillis),
            compact = compact, large = large, progress = progress, watched = finished, downloaded = downloaded,
        )
    }
}

/** Group chips (pick one), a divider, then type chips (pick any) in one scrolling row. */
@Composable
private fun FilterBar(groups: List<Pair<Long, String>>, filter: FeedFilter, onChange: (FeedFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (groups.isNotEmpty()) {
            FilterChip(filter.groupId == null, { onChange(filter.copy(groupId = null)) }, { Text(stringResource(Res.string.feed_all)) })
            groups.forEach { (id, name) -> FilterChip(filter.groupId == id, { onChange(filter.copy(groupId = id)) }, { Text(name) }) }
            VerticalDivider(Modifier.padding(horizontal = Spacing.xs).height(Spacing.xl))
        }
        ContentType.entries.forEach { t ->
            val on = t in filter.types
            FilterChip(
                on, { onChange(filter.copy(types = filter.types.toggle(t))) }, { Text(stringResource(typeLabel(t))) },
                leadingIcon = if (on) { { Icon(Icons.Default.Check, null, Modifier.size(18.dp)) } } else null,
            )
        }
    }
}

@Composable
private fun LayoutMenu(expanded: Boolean, onDismiss: () -> Unit, current: FeedDensity?, width: Dp, onPick: (FeedDensity) -> Unit) {
    DropdownMenu(expanded, onDismiss) {
        FeedDensity.entries.forEach { d ->
            val label = when (d) {
                FeedDensity.AUTO -> stringResource(Res.string.feed_layout_auto)
                FeedDensity.ONE -> stringResource(Res.string.feed_layout_one)
                FeedDensity.LIST -> stringResource(Res.string.feed_layout_list)
                else -> stringResource(Res.string.feed_layout_columns, d.columns!!)
            }
            DropdownMenuItem(
                { Text(label) }, { onDismiss(); onPick(d) },
                leadingIcon = { if (d == current) Icon(Icons.Default.Check, null) else Box(Modifier.size(24.dp)) },
                // a column count this window is too narrow for would silently fall back, so it is not offered
                enabled = d.columns == null || feedColumns(d, width.value.toInt()) == d.columns,
            )
        }
    }
}

/** The one-time archive offer, as an inline banner that never stretches across a wide window. */
@Composable
private fun ArchiveBanner(onEnable: () -> Unit, onLater: () -> Unit) {
    Surface(
        Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm).widthIn(max = Sizes.bannerMax).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(Modifier.padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.sm, bottom = Spacing.sm)) {
            Icon(Icons.Outlined.Inventory2, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = Spacing.md)) {
                Text(stringResource(Res.string.dlmenu_card_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(Res.string.dlmenu_card_body), Modifier.padding(top = Spacing.xs, end = Spacing.sm),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.align(Alignment.End).padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    TextButton(onLater) { Text(stringResource(Res.string.dlmenu_card_later)) }
                    FilledTonalButton(onEnable) { Text(stringResource(Res.string.dlmenu_card_on)) }
                }
            }
        }
    }
}
