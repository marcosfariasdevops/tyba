package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.feed
import io.gitlab.marcosfariasdev.tyba.core.library.feeds
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** One loaded feed section: its items so far, the next cursor, and the last error. */
internal data class FeedState(val items: List<SourcedItem> = emptyList(), val cursor: String? = null, val loading: Boolean = true, val error: String? = null)

/** Browse's Explore pane, owned by [SearchSession] so the picked source, section and loaded pages survive navigation. */
internal class ExploreSession(private val scope: CoroutineScope) {
    var source by mutableStateOf<String?>(null)
    /** Per source: its sections, or the error that kept them from loading. */
    val sections = mutableStateMapOf<String, Result<List<FeedSection>>>()
    val picked = mutableStateMapOf<String, String>()
    val feeds = mutableStateMapOf<Pair<String, String>, FeedState>()
    val grid = LazyGridState()

    fun loadSections(library: Library, source: String) {
        if (source in sections) return
        scope.launch {
            sections[source] = try {
                Result.success(library.feeds(source))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    fun load(library: Library, source: String, section: String, more: Boolean) {
        val key = source to section
        val prev = feeds[key]
        if (more && (prev == null || prev.loading || prev.cursor == null)) return
        if (!more && prev != null && (prev.loading || prev.error == null)) return
        feeds[key] = (if (more) prev!! else FeedState()).copy(loading = true, error = null)
        scope.launch {
            feeds[key] = try {
                val page = library.feed(source, section, if (more) prev?.cursor else null)
                val items = page.items.map { SourcedItem(source, it) }
                val all = if (more) (prev!!.items + items).distinctBy { it.item.id } else items
                FeedState(all, page.nextCursor?.takeIf { items.isNotEmpty() }, loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                (if (more) prev!! else FeedState()).copy(loading = false, error = e.message ?: e::class.simpleName ?: "error")
            }
        }
    }
}

@Composable
internal fun ExplorePane(
    library: Library, session: ExploreSession, sources: List<InstalledExtension>, layout: GridLayout?,
    subs: List<Subscription>, names: Map<String, String>, icons: Map<String, ByteArray>,
    onSubscribe: (Pair<String, CreatorRef>) -> Unit,
) = Column {
    if (sources.isEmpty()) {
        EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_none))
        return@Column
    }
    val source = session.source?.takeIf { s -> sources.any { it.id == s } } ?: sources.first().id
    LaunchedEffect(source) { session.loadSections(library, source) }
    if (sources.size > 1) ChipRow(Modifier.padding(vertical = Spacing.xs)) {
        sources.forEach { e ->
            FilterChip(e.id == source, { session.source = e.id }, { Text(e.name) }, leadingIcon = { ExtensionIcon(e.name, icons[e.id], FilterChipDefaults.IconSize) })
        }
    }
    val sections = session.sections[source]
    sections?.exceptionOrNull()?.let { e ->
        Text(stringResource(Res.string.explore_failed, e.message ?: e::class.simpleName.orEmpty()), Modifier.padding(Spacing.gutter), color = MaterialTheme.colorScheme.error)
        return@Column
    }
    val list = sections?.getOrNull()
    val section = list?.let { l -> l.firstOrNull { it.id == session.picked[source] } ?: l.firstOrNull() }
    if (list != null && list.size > 1) PrimaryScrollableTabRow(list.indexOf(section).coerceAtLeast(0), minTabWidth = 0.dp, edgePadding = Spacing.sm) {
        list.forEach { t ->
            Tab(t == section, { session.picked[source] = t.id }, Modifier.height(48.dp)) {
                Text(t.title, Modifier.padding(horizontal = Spacing.md), maxLines = 1, style = MaterialTheme.typography.titleSmall,
                    color = if (t == section) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (section != null) LaunchedEffect(source, section.id) {
        session.load(library, source, section.id, more = false)
        session.grid.scrollToItem(0)
    }
    val state = section?.let { session.feeds[source to it.id] }
    LoadingBar(list == null || state?.loading == true)
    state?.error?.let { msg ->
        Text(stringResource(Res.string.explore_failed, msg), Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
    }
    when {
        layout == null -> {}
        state == null || (state.loading && state.items.isEmpty()) -> MediaGrid(layout) { loadingSkeletons(layout) }
        state.items.isEmpty() && state.error == null -> EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_empty))
        else -> MediaGrid(layout, session.grid) {
            sourcedItems(state.items, layout, subs, names, icons, onSubscribe)
            if (state.loading) moreSkeletons(layout)
            else if (state.cursor != null) item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                TextButton({ session.load(library, source, section.id, more = true) }, Modifier.fillMaxWidth().padding(Spacing.sm)) {
                    Text(stringResource(Res.string.browse_load_more))
                }
            }
        }
    }
}
