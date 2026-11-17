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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.enqueue
import io.gitlab.marcosfariasdev.tyba.core.library.playNext
import io.gitlab.marcosfariasdev.tyba.core.library.search
import io.gitlab.marcosfariasdev.tyba.core.library.subscribe
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@Composable
fun BrowseScreen(library: Library) {
    var tab by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        AppBar(stringResource(Res.string.nav_browse))
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(Res.string.browse_tab_sources)) })
            Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(Res.string.browse_tab_extensions)) })
        }
        Box(Modifier.weight(1f)) {
            if (tab == 0) SourcesPane(library) else SettingsPage { ExtensionSettings(library) }
        }
    }
}

@Composable
private fun SourcesPane(library: Library) {
    val installed by library.db.extensions().observeInstalled().collectAsState(emptyList())
    val searchable = installed.filter { runCatching { Capability.SEARCH in it.parsedManifest().capabilities }.getOrDefault(false) }
    val subs by library.db.subscriptions().observe().collectAsState(emptyList())
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val source = searchable.firstOrNull { it.id == picked } ?: searchable.firstOrNull()
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Item>?>(null) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val player = LocalPlayerUi.current
    val uriHandler = LocalUriHandler.current

    fun run(more: Boolean) {
        val src = source?.id ?: return
        if (loading || query.isBlank()) return
        scope.launch {
            loading = true
            error = null
            try {
                val page = library.search(src, query.trim(), if (more) cursor else null)
                results = if (more) results.orEmpty() + page.items else page.items
                cursor = page.nextCursor
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: e::class.simpleName
            } finally {
                loading = false
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (source == null) {
                EmptyScreen(Icons.Default.Explore, stringResource(Res.string.browse_no_extensions))
                return@Column
            }
            if (searchable.size > 1) Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                searchable.forEach { e ->
                    FilterChip(e.id == source.id, { picked = e.id; results = null; cursor = null }, { Text(e.name) })
                }
            }
            OutlinedTextField(
                query,
                { query = it },
                Modifier.fillMaxWidth().padding(8.dp),
                label = { Text(stringResource(Res.string.browse_hint, source.name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { run(more = false) }),
                trailingIcon = { IconButton({ run(more = false) }) { Icon(Icons.Default.Search, stringResource(Res.string.browse_search)) } },
            )
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { Text(stringResource(Res.string.browse_failed, it), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
            val list = results
            if (list != null && list.isEmpty() && !loading && error == null) {
                Text(stringResource(Res.string.browse_no_results), Modifier.padding(16.dp))
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(list.orEmpty(), key = { it.id }) { item ->
                    var menu by remember { mutableStateOf(false) }
                    val creator = item.creator
                    val subscribed = creator != null && subs.any { it.source == source.id && it.creatorId == creator.id }
                    val line = listOfNotNull(creator?.name, stringResource(typeLabel(item.type)), item.durationSeconds?.let(::duration)).joinToString(" · ")
                    ListItem(
                        headlineContent = { Text(item.title, maxLines = 2) },
                        supportingContent = { Text(line) },
                        leadingContent = {
                            Box(Modifier.size(width = 120.dp, height = 68.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                                AsyncImage(item.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                        },
                        trailingContent = {
                            Box {
                                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, stringResource(Res.string.feed_more)) }
                                DropdownMenu(menu, { menu = false }) {
                                    if (creator != null) DropdownMenuItem(
                                        { Text(stringResource(if (subscribed) Res.string.browse_subscribed else Res.string.browse_subscribe, creator.name)) },
                                        {
                                            menu = false
                                            scope.launch {
                                                library.subscribe(source.id, creator)
                                                snackbar.showSnackbar(getString(Res.string.browse_subscribed, creator.name))
                                            }
                                        },
                                        enabled = !subscribed,
                                    )
                                    DropdownMenuItem({ Text(stringResource(Res.string.feed_play_next)) }, {
                                        menu = false
                                        scope.launch { library.playNext(item.toPlayItem(source.id)); snackbar.showSnackbar(getString(Res.string.feed_playing_next)) }
                                    })
                                    DropdownMenuItem({ Text(stringResource(Res.string.feed_add_to_queue)) }, {
                                        menu = false
                                        scope.launch { library.enqueue(item.toPlayItem(source.id)); snackbar.showSnackbar(getString(Res.string.feed_added_to_queue)) }
                                    })
                                    DropdownMenuItem({ Text(stringResource(Res.string.feed_open_in_browser)) }, {
                                        menu = false
                                        runCatching { uriHandler.openUri(item.url) }
                                    })
                                }
                            }
                        },
                        modifier = Modifier.clickable { player.open(item.toPlayItem(source.id)) },
                    )
                }
                if (cursor != null && !loading) item {
                    TextButton({ run(more = true) }, Modifier.fillMaxWidth().padding(8.dp)) { Text(stringResource(Res.string.browse_load_more)) }
                }
            }
        }
    }
}
