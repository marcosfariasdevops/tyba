package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.core.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.feed
import io.gitlab.marcosfariasdev.tyba.core.library.refresh
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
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

private fun typeLabel(t: ContentType): StringResource = when (t) {
    ContentType.VIDEO -> Res.string.feed_type_video
    ContentType.LIVE -> Res.string.feed_type_live
    ContentType.PODCAST -> Res.string.feed_type_podcast
}

private fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v

private fun duration(s: Long): String {
    val h = s / 3600
    val m = s / 60 % 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(library: Library) {
    var filter by remember { mutableStateOf(FeedFilter()) }
    val items by remember(filter) { library.feed(filter) }.collectAsState(emptyList())
    val groups by library.db.groups().observe().collectAsState(emptyList())
    val subs by library.db.subscriptions().observe().collectAsState(emptyList())
    val installed by library.db.extensions().observeInstalled().collectAsState(emptyList())
    var refreshing by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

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
    val dateFmt = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val sources = subs.map { it.source }.distinct()

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(filter.groupId == null, { filter = filter.copy(groupId = null) }, { Text(stringResource(Res.string.feed_all)) })
                    groups.forEach { g ->
                        FilterChip(filter.groupId == g.id, { filter = filter.copy(groupId = g.id) }, { Text(g.name) })
                    }
                }
                IconButton(::refresh) { Icon(Icons.Default.Refresh, stringResource(Res.string.feed_refresh)) }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ContentType.entries.forEach { t ->
                    FilterChip(t in filter.types, { filter = filter.copy(types = filter.types.toggle(t)) }, { Text(stringResource(typeLabel(t))) })
                }
                sources.forEach { s ->
                    val label = if (s == RSS_SOURCE) stringResource(Res.string.feed_source_rss) else installed.firstOrNull { it.id == s }?.name ?: s
                    FilterChip(s in filter.sources, { filter = filter.copy(sources = filter.sources.toggle(s)) }, { Text(label) })
                }
            }
            PullToRefreshBox(refreshing, ::refresh, Modifier.fillMaxSize()) {
                if (items.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) {
                        Text(stringResource(if (subs.isEmpty()) Res.string.feed_empty_no_subs else Res.string.feed_empty_no_items))
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(items, key = { "${it.source}/${it.itemId}" }) { item ->
                            val typeText = stringResource(typeLabel(item.type))
                            val sub = listOfNotNull(
                                item.creatorName,
                                typeText,
                                item.publishedAtMillis?.let { dateFmt.format(Instant.ofEpochMilli(it).atZone(zone)) },
                                item.durationSeconds?.let(::duration),
                            ).joinToString(" · ")
                            ListItem(
                                headlineContent = { Text(item.title, maxLines = 2) },
                                supportingContent = { Text(sub) },
                                modifier = Modifier.clickable { runCatching { uriHandler.openUri(item.url) } },
                            )
                        }
                    }
                }
            }
        }
    }
}
