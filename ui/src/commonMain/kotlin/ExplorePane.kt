package io.gitlab.marcosfariasdev.tyba.ui

// why: PROTOTYPE on branch proto/explore-bar (tag prototype/explore-bar); throwaway, never merge this file as is

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.feed
import io.gitlab.marcosfariasdev.tyba.core.library.feeds
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

object ExploreProto {
    val variants = listOf("A" to "Chips: Todas + fontes | categorias", "B" to "Menu de fonte | categorias", "C" to "Ícones de fonte | categorias")
    var variant by mutableStateOf("A")
    // why: the shot fixtures fake-tube and fake-live have no script, so their sections and items are stubbed in shots
    var stub = false
    val stubSections = mapOf(
        "fake-tube" to listOf(FeedSection("trending", "Trending"), FeedSection("recent", "Recent"), FeedSection("music", "Music"), FeedSection("gaming", "Gaming")),
        "fake-live" to listOf(FeedSection("live", "Live now"), FeedSection("recent", "Recent")),
    )
}

internal const val ALL_SOURCES = "*"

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
                Result.success(ExploreProto.stubSections[source]?.takeIf { ExploreProto.stub } ?: library.feeds(source))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private suspend fun stubFeed(library: Library, source: String, section: String): List<Item> {
        val rows = library.db.feed().observe().first().filter { it.source == source }.map {
            Item(it.itemId, it.type, it.title, it.url, CreatorRef(it.creatorId, it.creatorName), it.thumbnail, it.durationSeconds, it.publishedAtMillis, it.membersOnly)
        }
        return when (section) {
            "music" -> rows.filter { it.type == ContentType.MUSIC }
            "live" -> rows.filter { it.type == ContentType.LIVE }
            "trending" -> rows.reversed()
            else -> rows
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
                if (ExploreProto.stub && source in ExploreProto.stubSections) FeedState(stubFeed(library, source, section).map { SourcedItem(source, it) }, loading = false)
                else {
                    val page = library.feed(source, section, if (more) prev?.cursor else null)
                    val items = page.items.map { SourcedItem(source, it) }
                    val all = if (more) (prev!!.items + items).distinctBy { it.item.id } else items
                    FeedState(all, page.nextCursor?.takeIf { items.isNotEmpty() }, loading = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                (if (more) prev!! else FeedState()).copy(loading = false, error = e.message ?: e::class.simpleName ?: "error")
            }
        }
    }
}

internal class ExploreView(
    val sources: List<InstalledExtension>, val source: String, val sections: List<FeedSection>?, val section: FeedSection?,
    val sectionsError: String?, val state: FeedState?, val loadMore: (() -> Unit)?,
    val pickSource: (String) -> Unit, val pickSection: (String) -> Unit,
)

@Composable
internal fun rememberExplore(library: Library, session: ExploreSession, sources: List<InstalledExtension>): ExploreView? {
    if (sources.isEmpty()) return null
    val ids = sources.map { it.id }
    val source = session.source?.takeIf { it in ids || (it == ALL_SOURCES && ids.size > 1) } ?: if (ids.size > 1) ALL_SOURCES else ids.first()
    val members = if (source == ALL_SOURCES) ids else listOf(source)
    LaunchedEffect(members) { members.forEach { session.loadSections(library, it) } }
    val loaded = members.mapNotNull { s -> session.sections[s]?.getOrNull()?.let { s to it } }
    val pending = members.any { it !in session.sections }
    val sectionsError = members.firstNotNullOfOrNull { session.sections[it]?.exceptionOrNull() }
        ?.takeIf { loaded.isEmpty() && !pending }?.let { it.message ?: it::class.simpleName.orEmpty() }
    // why: sections match across sources by id, so "Recent" picked under All loads every source's Recent
    val sections = if (loaded.isEmpty()) null else loaded.flatMap { it.second }.distinctBy { it.id }
    val section = sections?.let { l -> l.firstOrNull { it.id == session.picked[source] } ?: l.firstOrNull() }
    val feeding = section?.let { sec -> loaded.filter { (_, l) -> l.any { it.id == sec.id } }.map { it.first } }.orEmpty()
    if (section != null) LaunchedEffect(source, section.id, feeding) {
        feeding.forEach { session.load(library, it, section.id, more = false) }
        session.grid.scrollToItem(0)
    }
    val states = feeding.mapNotNull { session.feeds[it to section!!.id]?.let { st -> it to st } }
    val state = if (section == null || states.isEmpty()) null else FeedState(
        items = states.flatMap { it.second.items }.let { all -> if (states.size > 1) all.sortedByDescending { it.item.publishedAtMillis ?: 0 } else all },
        cursor = states.firstNotNullOfOrNull { it.second.cursor },
        loading = pending || states.size < feeding.size || states.any { it.second.loading },
        error = states.mapNotNull { it.second.error }.takeIf { it.isNotEmpty() }?.joinToString("; "),
    )
    return ExploreView(
        sources, source, sections, section, sectionsError, state,
        loadMore = section?.let { sec -> { states.filter { it.second.cursor != null }.forEach { session.load(library, it.first, sec.id, more = true) } } },
        pickSource = { session.source = it },
        pickSection = { session.picked[source] = it },
    )
}

@Composable
internal fun ExploreBar(view: ExploreView, icons: Map<String, ByteArray>, modifier: Modifier = Modifier) = ChipRow(modifier) {
    val multi = view.sources.size > 1
    if (multi) when (ExploreProto.variant) {
        "A" -> {
            FilterChip(view.source == ALL_SOURCES, { view.pickSource(ALL_SOURCES) }, { Text(stringResource(Res.string.common_all)) },
                leadingIcon = { Icon(Icons.Default.Apps, null, Modifier.size(FilterChipDefaults.IconSize)) })
            view.sources.forEach { e ->
                FilterChip(view.source == e.id, { view.pickSource(e.id) }, { Text(e.name) }, leadingIcon = { ExtensionIcon(e.name, icons[e.id], FilterChipDefaults.IconSize) })
            }
        }
        "B" -> SourceMenuChip(view, icons)
        else -> {
            val all = stringResource(Res.string.common_all)
            FilledTonalIconToggleButton(view.source == ALL_SOURCES, { view.pickSource(ALL_SOURCES) }, Modifier.semantics { contentDescription = all }) {
                Icon(Icons.Default.Apps, null)
            }
            view.sources.forEach { e ->
                FilledTonalIconToggleButton(view.source == e.id, { view.pickSource(e.id) }, Modifier.semantics { contentDescription = e.name }) {
                    ExtensionIcon(e.name, icons[e.id], 24.dp)
                }
            }
        }
    }
    val sections = view.sections.orEmpty().filter { it.title.isNotEmpty() }
    if (multi && sections.isNotEmpty()) VerticalDivider(Modifier.padding(horizontal = Spacing.xs).height(Spacing.xl))
    if (sections.size > 1) sections.forEach { s -> FilterChip(s == view.section, { view.pickSection(s.id) }, { Text(s.title) }) }
}

@Composable
private fun SourceMenuChip(view: ExploreView, icons: Map<String, ByteArray>) = Box {
    var open by remember { mutableStateOf(false) }
    val picked = view.sources.firstOrNull { it.id == view.source }
    FilterChip(
        true, { open = true }, { Text(picked?.name ?: stringResource(Res.string.common_all)) },
        leadingIcon = { if (picked != null) ExtensionIcon(picked.name, icons[picked.id], FilterChipDefaults.IconSize) else Icon(Icons.Default.Apps, null, Modifier.size(FilterChipDefaults.IconSize)) },
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
    )
    DropdownMenu(open, { open = false }) {
        DropdownMenuItem(
            { Text(stringResource(Res.string.common_all)) }, { open = false; view.pickSource(ALL_SOURCES) },
            leadingIcon = { Icon(Icons.Default.Apps, null) },
            trailingIcon = { if (view.source == ALL_SOURCES) Icon(Icons.Default.Check, null) },
        )
        view.sources.forEach { e ->
            DropdownMenuItem(
                { Text(e.name) }, { open = false; view.pickSource(e.id) },
                leadingIcon = { ExtensionIcon(e.name, icons[e.id], 24.dp) },
                trailingIcon = { if (view.source == e.id) Icon(Icons.Default.Check, null) },
            )
        }
    }
}

@Composable
internal fun ExplorePane(
    view: ExploreView?, session: ExploreSession, layout: GridLayout?,
    subs: List<Subscription>, names: Map<String, String>, icons: Map<String, ByteArray>,
    onSubscribe: (Pair<String, CreatorRef>) -> Unit,
) = Column {
    if (view == null) {
        EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_none))
        return@Column
    }
    view.sectionsError?.let { msg ->
        Text(stringResource(Res.string.explore_failed, msg), Modifier.padding(Spacing.gutter), color = MaterialTheme.colorScheme.error)
        return@Column
    }
    val state = view.state
    LoadingBar(view.sections == null || state?.loading == true)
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
                TextButton({ view.loadMore?.invoke() }, Modifier.fillMaxWidth().padding(Spacing.sm)) {
                    Text(stringResource(Res.string.browse_load_more))
                }
            }
        }
    }
}

@Composable
internal fun ExploreProtoSwitcher(modifier: Modifier = Modifier) {
    val i = ExploreProto.variants.indexOfFirst { it.first == ExploreProto.variant }
    fun go(d: Int) { ExploreProto.variant = ExploreProto.variants[(i + d).mod(ExploreProto.variants.size)].first }
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface, shadowElevation = 6.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ go(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Variante anterior") }
            Text("${ExploreProto.variants[i].first} · ${ExploreProto.variants[i].second}", style = MaterialTheme.typography.labelLarge)
            IconButton({ go(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Próxima variante") }
        }
    }
}
