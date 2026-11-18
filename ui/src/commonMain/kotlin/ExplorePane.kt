package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.gitlab.marcosfariasdev.tyba.core.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.core.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.SourcedItem
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.feed
import io.gitlab.marcosfariasdev.tyba.core.library.feeds
import io.gitlab.marcosfariasdev.tyba.core.library.newestFirst
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal const val ALL_SOURCES = "*"

internal data class FeedState(val items: List<SourcedItem> = emptyList(), val cursor: String? = null, val loading: Boolean = true, val error: String? = null)

/** Browse's Explore pane, owned by [SearchSession] so the picked source, section and loaded pages survive navigation. */
internal class ExploreSession(private val scope: CoroutineScope) {
    /** Per source: its sections, or the error that kept them from loading. */
    val sections = mutableStateMapOf<String, Result<List<FeedSection>>>()
    val picked = mutableStateMapOf<String, String>()
    val feeds = mutableStateMapOf<Pair<String, String>, FeedState>()
    val grid = LazyGridState()

    fun loadSections(library: Library, source: String) {
        if (source in sections) return
        val (ext, sid) = parseSourceKey(source)
        scope.launch {
            sections[source] = try {
                Result.success(library.feeds(ext, sid))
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
        val (ext, sid) = parseSourceKey(source)
        scope.launch {
            feeds[key] = try {
                val page = library.feed(ext, section, if (more) prev?.cursor else null, sid)
                val items = page.items.map { SourcedItem(ext, it, sid) }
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

/** [sections]: each feeding source's sections, in source order. [section] null: the All view, every source's first section newest first. */
internal class ExploreView(
    val sources: List<BrowseSource>, val source: String, val sections: List<Pair<BrowseSource, List<FeedSection>>>?, val section: FeedSection?,
    val sectionsError: String?, val state: FeedState?, val loadMore: (() -> Unit)?,
    val resetScope: () -> Unit, val pickSection: (String, String) -> Unit,
)

@Composable
internal fun rememberExplore(library: Library, session: ExploreSession, sources: List<BrowseSource>, scope: SearchScope): ExploreView? {
    if (sources.isEmpty()) return null
    val ids = sources.map { it.key }
    // why: Explore follows the search scope; a scope of every feeding source (or none of them) is All
    val members = ids.filter { it in scope.picked }.takeIf { it.isNotEmpty() && it.size < ids.size } ?: ids
    val source = if (members.size == 1) members.first() else ALL_SOURCES
    val all = source == ALL_SOURCES
    LaunchedEffect(members) { members.forEach { session.loadSections(library, it) } }
    val loaded = members.mapNotNull { s -> session.sections[s]?.getOrNull()?.takeIf { it.isNotEmpty() }?.let { s to it } }
    val pending = members.any { it !in session.sections }
    val sectionsError = members.firstNotNullOfOrNull { session.sections[it]?.exceptionOrNull() }
        ?.takeIf { loaded.isEmpty() && !pending }?.let { it.message ?: it::class.simpleName.orEmpty() }
    // why: under All each source shows its first section, so one source's many live categories cannot crowd out the rest
    val section = if (all) null else loaded.firstOrNull()?.second?.let { l -> l.firstOrNull { it.id == session.picked[source] } ?: l.first() }
    val feeding = if (all) loaded.map { (s, l) -> s to l.first().id } else loaded.map { (s, _) -> s to section!!.id }
    LaunchedEffect(source, feeding) {
        feeding.forEach { (s, sec) -> session.load(library, s, sec, more = false) }
        session.grid.scrollToItem(0)
    }
    val states = feeding.mapNotNull { k -> session.feeds[k]?.let { k to it } }
    val state = if (states.isEmpty()) null else FeedState(
        items = if (all) newestFirst(states.map { it.second.items }) else states.single().second.items,
        cursor = states.firstNotNullOfOrNull { it.second.cursor },
        loading = pending || states.size < feeding.size || states.any { it.second.loading },
        error = states.mapNotNull { it.second.error }.takeIf { it.isNotEmpty() }?.joinToString("; "),
    )
    val byId = sources.associateBy { it.key }
    return ExploreView(
        sources, source, loaded.takeIf { it.isNotEmpty() }?.map { (s, l) -> byId.getValue(s) to l }, section, sectionsError, state,
        loadMore = { states.filter { it.second.cursor != null }.forEach { (k, _) -> session.load(library, k.first, k.second, more = true) } },
        resetScope = { scope.picked = emptySet() },
        pickSection = { s, id -> session.picked[s] = id; if (ids.size > 1) scope.picked = setOf(s) },
    )
}

internal val ExploreView.hasBar get() = (source != ALL_SOURCES && sources.size > 1) || namedSections.isNotEmpty()

private val ExploreView.namedSections get() = sections.orEmpty().flatMap { it.second }.filter { it.title.isNotEmpty() }

/** One source in scope: its "source x" chip and its sections inline. Two or more: one "Sections" chip with a popup grouped by source. */
@Composable
internal fun ExploreBar(
    view: ExploreView, icons: Map<String, ByteArray>, modifier: Modifier = Modifier, searching: Boolean = false, onLeaveSearch: () -> Unit = {},
) = ChipRow(modifier) {
    val texts = LocalExtensionTexts.current
    if (view.source == ALL_SOURCES) {
        SectionsPopupChip(view, icons, onLeaveSearch)
        return@ChipRow
    }
    val src = view.sources.first { it.key == view.source }
    val name = texts.of(src.extensionId, src.name)
    if (view.sources.size > 1) {
        val label = stringResource(Res.string.explore_show_all_sources)
        FilterChip(
            true, view.resetScope, { Text(name) }, Modifier.semantics { contentDescription = label },
            leadingIcon = { ExtensionIcon(name, icons[src.key], FilterChipDefaults.IconSize) },
            trailingIcon = { Icon(Icons.Default.Close, null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
    }
    view.sections.orEmpty().firstOrNull { it.first.key == src.key }?.second.orEmpty().filter { it.title.isNotEmpty() }.forEach { sec ->
        // why: while searching the feed is not what is on screen, so no section reads as picked
        FilterChip(
            !searching && view.section?.id == sec.id, { onLeaveSearch(); view.pickSection(src.key, sec.id) }, { Text(texts.of(src.extensionId, sec.title)) },
            leadingIcon = { Icon(feedSectionIcon(sec.title), null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionsPopupChip(view: ExploreView, icons: Map<String, ByteArray>, onLeaveSearch: () -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val texts = LocalExtensionTexts.current
    val gap = with(LocalDensity.current) { 4.dp.roundToPx() }
    val below = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset(anchorBounds.left, anchorBounds.bottom + gap)
        }
    }
    FilterChip(
        open, { open = true }, { Text(stringResource(Res.string.explore_sections)) },
        leadingIcon = { Icon(Icons.Default.Schedule, null, Modifier.size(FilterChipDefaults.IconSize)) },
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
    )
    if (!open) return@Box
    Popup(below, { open = false }, properties = PopupProperties(focusable = true, dismissOnClickOutside = true)) {
        val shape = MaterialTheme.shapes.large
        Surface(Modifier.widthIn(max = 520.dp).heightIn(max = 420.dp).shadow(8.dp, shape), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                view.sections.orEmpty().forEach { (e, secs) ->
                    val named = secs.filter { it.title.isNotEmpty() }
                    if (named.isEmpty()) return@forEach
                    val name = texts.of(e.extensionId, e.name)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        ExtensionIcon(name, icons[e.key], FilterChipDefaults.IconSize)
                        Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        named.forEach { sec ->
                            FilterChip(
                                false, { open = false; onLeaveSearch(); view.pickSection(e.key, sec.id) }, { Text(texts.of(e.extensionId, sec.title)) },
                                leadingIcon = { Icon(feedSectionIcon(sec.title), null, Modifier.size(FilterChipDefaults.IconSize)) },
                            )
                        }
                    }
                }
            }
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
