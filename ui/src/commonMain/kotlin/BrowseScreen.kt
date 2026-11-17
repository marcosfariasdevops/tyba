package io.gitlab.marcosfariasdev.tyba.ui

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.core.library.Library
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
            if (tab == 0) SourcesPane(library) else ExtensionsPane(library)
        }
    }
}

@Composable
private fun SourcesPane(library: Library) {
    // why: null until loaded, so the first frame is not "install an extension"
    val installed by remember { library.db.extensions().observeInstalled() }.collectAsState(null)
    val searchable = installed.orEmpty().filter { runCatching { Capability.SEARCH in it.parsedManifest().capabilities }.getOrDefault(false) }
    val subs by remember { library.db.subscriptions().observe() }.collectAsState(emptyList())
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val source = searchable.firstOrNull { it.id == picked } ?: searchable.firstOrNull()
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Item>?>(null) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val player = LocalPlayerUi.current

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

    Column(Modifier.fillMaxSize()) {
        if (installed == null) return@Column
        if (source == null) {
            EmptyState(Icons.Default.Explore, stringResource(Res.string.browse_no_extensions))
            return@Column
        }
        if (searchable.size > 1) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            searchable.forEach { e ->
                FilterChip(e.id == source.id, { picked = e.id; results = null; cursor = null }, { Text(e.name) })
            }
        }
        OutlinedTextField(
            query,
            { query = it },
            Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.sm),
            label = { Text(stringResource(Res.string.browse_hint, source.name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { run(more = false) }),
            trailingIcon = { IconAction(Icons.Default.Search, stringResource(Res.string.browse_search), { run(more = false) }) },
        )
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(stringResource(Res.string.browse_failed, it), Modifier.padding(Spacing.gutter), color = MaterialTheme.colorScheme.error) }
        val list = results
        if (list != null && list.isEmpty() && !loading && error == null) {
            Text(stringResource(Res.string.browse_no_results), Modifier.padding(Spacing.gutter), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list.orEmpty(), key = { it.id }) { item ->
                val creator = item.creator
                val subscribed = creator != null && subs.any { it.source == source.id && it.creatorId == creator.id }
                val play = remember(item, source.id) { item.toPlayItem(source.id) }
                MediaRow(
                    play, { player.open(play) },
                    meta = metaLine(creator?.name, item.publishedAtMillis),
                    actions = listOfNotNull(
                        creator?.let {
                            ItemAction(
                                stringResource(if (subscribed) Res.string.browse_subscribed else Res.string.browse_subscribe, it.name),
                                if (subscribed) Icons.Default.Check else Icons.Default.Add,
                                enabled = !subscribed,
                            ) { scope.launch { library.subscribe(source.id, it); notices.show(getString(Res.string.browse_subscribed, it.name)) } }
                        },
                    ),
                )
            }
            if (cursor != null && !loading) item {
                TextButton({ run(more = true) }, Modifier.fillMaxWidth().padding(Spacing.sm)) { Text(stringResource(Res.string.browse_load_more)) }
            }
        }
    }
}
