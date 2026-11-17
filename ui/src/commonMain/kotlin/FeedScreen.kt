package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.layout.FlowRow
import io.gitlab.marcosfariasdev.tyba.core.library.groupByDay
import java.time.LocalDate
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.download.archiveCardDone
import io.gitlab.marcosfariasdev.tyba.core.download.key
import io.gitlab.marcosfariasdev.tyba.core.download.setArchiveCardDone
import io.gitlab.marcosfariasdev.tyba.core.download.setArchiveEnabled
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.core.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.enqueue
import io.gitlab.marcosfariasdev.tyba.core.library.feed
import io.gitlab.marcosfariasdev.tyba.core.library.playNext
import io.gitlab.marcosfariasdev.tyba.core.library.refresh
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.watched
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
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

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FeedScreen(library: Library) {
    var filter by remember { mutableStateOf(FeedFilter()) }
    val items by remember(filter) { library.feed(filter) }.collectAsState(emptyList())
    val groups by library.db.groups().observe().collectAsState(emptyList())
    val subs by library.db.subscriptions().observe().collectAsState(emptyList())
    val installed by library.db.extensions().observeInstalled().collectAsState(emptyList())
    var refreshing by remember { mutableStateOf(false) }
    var filterSheet by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val player = LocalPlayerUi.current
    val watched by remember { library.watched() }.collectAsState(emptyMap())
    val downloads = player.downloads
    val doneKeys by remember { downloads.downloads() }.collectAsState(emptyList())
    val doneSet = doneKeys.filter { it.status == DownloadStatus.DONE }.map { it.key }.toSet()
    val cardDone by library.archiveCardDone().collectAsState(true)
    val addedToDownloads = stringResource(Res.string.dlmenu_added)

    if (filter.groupId != null && groups.none { it.id == filter.groupId }) filter = filter.copy(groupId = null)

    fun refresh() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            try {
                val r = library.refresh()
                if (r.failed.isNotEmpty()) snackbar.showSnackbar(getString(Res.string.feed_failed, r.failed.size))
                if (r.noExtension > 0) snackbar.showSnackbar(getString(Res.string.feed_no_extension, r.noExtension))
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

    val zone = remember { ZoneId.systemDefault() }
    val sources = subs.map { it.source }.distinct()

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            AppBar(stringResource(Res.string.nav_feed)) {
                val filtered = filter.types.isNotEmpty() || filter.sources.isNotEmpty()
                IconButton({ filterSheet = true }) {
                    Icon(
                        Icons.Default.FilterList,
                        stringResource(Res.string.feed_filter),
                        tint = if (filtered) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                    )
                }
                IconButton(::refresh, enabled = !refreshing) { Icon(Icons.Default.Refresh, stringResource(Res.string.feed_refresh)) }
            }
            if (groups.isNotEmpty()) GroupTabs(groups.map { it.id to it.name }, filter.groupId) { filter = filter.copy(groupId = it) }
            if (!cardDone) ElevatedCard(Modifier.fillMaxWidth().padding(8.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(Res.string.dlmenu_card_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(Res.string.dlmenu_card_body), style = MaterialTheme.typography.bodyMedium)
                    Row {
                        TextButton({ scope.launch { library.setArchiveEnabled(true); library.setArchiveCardDone() } }) { Text(stringResource(Res.string.dlmenu_card_on)) }
                        TextButton({ scope.launch { library.setArchiveCardDone() } }) { Text(stringResource(Res.string.dlmenu_card_later)) }
                    }
                }
            }
            PullToRefreshBox(refreshing, ::refresh, Modifier.fillMaxSize()) {
                if (items.isEmpty()) {
                    EmptyScreen(Icons.Default.NewReleases, stringResource(if (subs.isEmpty()) Res.string.feed_empty_no_subs else Res.string.feed_empty_no_items))
                } else {
                    val days = groupByDay(items, LocalDate.now(zone), zone) { it.publishedAtMillis ?: it.fetchedAtMillis }
                    LazyColumn(Modifier.fillMaxSize()) {
                      days.forEach { (day, dayItems) ->
                        item(key = "day/$day") { SectionHeader(dayLabel(day)) }
                        items(dayItems, key = { "${it.source}/${it.itemId}" }) { item ->
                            val typeText = stringResource(typeLabel(item.type))
                            val h = watched["${item.source}/${item.itemId}"]
                            val finished = h?.finished == true
                            val hDur = h?.durationMillis ?: 0L
                            val progress = when {
                                finished -> 1f
                                h != null && hDur > 0 && h.positionMillis > 0 -> (h.positionMillis.toFloat() / hDur).coerceIn(0f, 1f)
                                else -> null
                            }
                            val sub = listOfNotNull(
                                item.creatorName,
                                typeText,
                                item.durationSeconds?.let(::duration),
                                if ("${item.source}/${item.itemId}" in doneSet) stringResource(Res.string.dlmenu_badge) else null,
                                if (finished) stringResource(Res.string.feed_watched) else null,
                            ).joinToString(" \u00b7 ")
                            var menu by remember { mutableStateOf(false) }
                            val queued = stringResource(Res.string.feed_added_to_queue)
                            val playingNext = stringResource(Res.string.feed_playing_next)
                            ListItem(
                                headlineContent = { Text(item.title, maxLines = 2) },
                                supportingContent = { Text(sub) },
                                leadingContent = {
                                    Box(Modifier.size(width = 120.dp, height = 68.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                        AsyncImage(item.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                        item.durationSeconds?.let {
                                            Text(duration(it), Modifier.align(Alignment.BottomEnd).padding(4.dp), style = MaterialTheme.typography.labelSmall)
                                        }
                                        if (progress != null) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().align(Alignment.BottomCenter))
                                    }
                                },
                                trailingContent = {
                                    Box {
                                        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(Res.string.feed_more)) }
                                        DropdownMenu(menu, { menu = false }) {
                                            DropdownMenuItem({ Text(stringResource(Res.string.feed_play_next)) }, {
                                                menu = false
                                                scope.launch { library.playNext(item.toPlayItem()); snackbar.showSnackbar(playingNext) }
                                            })
                                            DropdownMenuItem({ Text(stringResource(Res.string.feed_add_to_queue)) }, {
                                                menu = false
                                                scope.launch { library.enqueue(item.toPlayItem()); snackbar.showSnackbar(queued) }
                                            })
                                            if (item.type != ContentType.LIVE) {
                                                DropdownMenuItem({ Text(stringResource(Res.string.dlmenu_download)) }, {
                                                    menu = false
                                                    scope.launch { downloads.download(item.toPlayItem(), audioOnly = false); snackbar.showSnackbar(addedToDownloads) }
                                                })
                                                DropdownMenuItem({ Text(stringResource(Res.string.dlmenu_download_audio)) }, {
                                                    menu = false
                                                    scope.launch { downloads.download(item.toPlayItem(), audioOnly = true); snackbar.showSnackbar(addedToDownloads) }
                                                })
                                            }
                                            DropdownMenuItem({ Text(stringResource(Res.string.feed_open_in_browser)) }, {
                                                menu = false
                                                runCatching { uriHandler.openUri(item.url) }
                                            })
                                        }
                                    }
                                },
                                modifier = Modifier.clickable { player.open(item.toPlayItem()) },
                            )
                        }
                      }
                    }
                }
            }
        }
    }

    if (filterSheet) ModalBottomSheet({ filterSheet = false }) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
            Text(stringResource(Res.string.feed_filter_types), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ContentType.entries.forEach { t ->
                    FilterChip(t in filter.types, { filter = filter.copy(types = filter.types.toggle(t)) }, { Text(stringResource(typeLabel(t))) })
                }
            }
            if (sources.isNotEmpty()) {
                Text(stringResource(Res.string.feed_filter_sources), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sources.forEach { s ->
                        val label = if (s == RSS_SOURCE) stringResource(Res.string.feed_source_rss) else installed.firstOrNull { it.id == s }?.name ?: s
                        FilterChip(s in filter.sources, { filter = filter.copy(sources = filter.sources.toggle(s)) }, { Text(label) })
                    }
                }
            }
        }
    }
}
