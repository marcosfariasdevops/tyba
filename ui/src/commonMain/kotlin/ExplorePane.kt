package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.core.library.sourceBusy
import io.gitlab.marcosfariasdev.tyba.core.library.AutoloadList
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.core.library.EXPLORE_ALL
import io.gitlab.marcosfariasdev.tyba.core.library.ExploreSession
import io.gitlab.marcosfariasdev.tyba.core.library.FeedState
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

internal const val ALL_SOURCES = EXPLORE_ALL

/** [sections]: each feeding source's sections, in source order. [section] null: the All view, every source's first section newest first. */
internal class ExploreView(
    val sources: List<BrowseSource>, val source: String, val sections: List<Pair<BrowseSource, List<FeedSection>>>?, val section: FeedSection?,
    val sectionsError: String?, val state: FeedState?, val loadMore: (() -> Unit)?,
    val resetScope: () -> Unit, val pickSection: (String, String) -> Unit,
)

@Composable
internal fun rememberExplore(explore: ExploreSession, grid: LazyGridState, sources: List<BrowseSource>, scope: SearchScope): ExploreView? {
    val ids = sources.map { it.key }
    LaunchedEffect(ids, scope.picked) { explore.show(ids, scope.picked) }
    val st by explore.state.collectAsState()
    LaunchedEffect(st?.source, st?.section?.id) { grid.scrollToItem(0) }
    val state = st
    if (sources.isEmpty() || state == null) return null
    val byId = sources.associateBy { it.key }
    return ExploreView(
        sources, state.source, state.sections?.map { (s, l) -> byId.getValue(s) to l }, state.section, state.sectionsError, state.feed,
        loadMore = explore::loadMore,
        resetScope = { scope.picked = emptySet() },
        pickSection = { s, id -> explore.pickSection(s, id); if (ids.size > 1) scope.picked = setOf(s) },
    )
}

internal val ExploreView.hasBar get() = (source != ALL_SOURCES && sources.size > 1) || namedSections.isNotEmpty()

private val ExploreView.namedSections get() = sections.orEmpty().flatMap { it.second }.filter { it.title.isNotEmpty() }

// why: one source in scope has room for its sections inline (the rest behind "+N"); two or more share one Sections chip with a popup grouped by source
@Composable
internal fun ExploreBar(
    view: ExploreView, icons: Map<String, ByteArray>, modifier: Modifier = Modifier, searching: Boolean = false, onLeaveSearch: () -> Unit = {},
) {
    val texts = LocalExtensionTexts.current
    if (view.source == ALL_SOURCES) {
        OverflowChipRow(listOf(ChipSegment(listOf(RowChip("sections", false, pinned = true) { SectionsPopupChip(view, icons, onLeaveSearch) }))), modifier)
        return
    }
    val src = view.sources.first { it.key == view.source }
    val name = texts.of(src.extensionId, src.name)
    val label = stringResource(Res.string.explore_show_all_sources)
    val sourceChip = if (view.sources.size > 1) RowChip("source", true, pinned = true) {
        FilterChip(
            true, view.resetScope, { Text(name) }, Modifier.semantics { contentDescription = label },
            leadingIcon = { ExtensionIcon(name, icons[src.key], FilterChipDefaults.IconSize) },
            trailingIcon = { Icon(Icons.Default.Close, null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
    } else null
    val sections = view.sections.orEmpty().firstOrNull { it.first.key == src.key }?.second.orEmpty().filter { it.title.isNotEmpty() }.map { sec ->
        // why: while searching the feed is not what is on screen, so no section reads as picked
        val picked = !searching && view.section?.id == sec.id
        RowChip("section/${sec.id}", picked) {
            FilterChip(
                picked, { onLeaveSearch(); view.pickSection(src.key, sec.id) }, { Text(texts.of(src.extensionId, sec.title)) },
                leadingIcon = { Icon(feedSectionIcon(sec.title), null, Modifier.size(FilterChipDefaults.IconSize)) },
            )
        }
    }
    OverflowChipRow(
        listOfNotNull(sourceChip?.let { ChipSegment(listOf(it)) }, ChipSegment(sections, collapseRank = 0, title = stringResource(Res.string.explore_sections))),
        modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionsPopupChip(view: ExploreView, icons: Map<String, ByteArray>, onLeaveSearch: () -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    val texts = LocalExtensionTexts.current
    FilterChip(
        open, { open = true }, { Text(stringResource(Res.string.explore_sections)) },
        leadingIcon = { Icon(Icons.Default.Schedule, null, Modifier.size(FilterChipDefaults.IconSize)) },
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
    )
    if (!open) return@Box
    ChipPopup({ open = false }) {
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

@Composable
internal fun ExplorePane(
    view: ExploreView?, grid: LazyGridState, layout: GridLayout?,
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
    val auto = autoload(AutoloadList.EXPLORE)
    val library = LocalPlayerUi.current.library
    val hidden = distractions()
    LoadingBar(view.sections == null || state?.loading == true)
    state?.error?.let { msg ->
        Text(stringResource(Res.string.explore_failed, msg), Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.sm), color = MaterialTheme.colorScheme.error)
    }
    when {
        layout == null -> {}
        state == null || (state.loading && state.items.isEmpty()) -> MediaGrid(layout) { loadingSkeletons(layout) }
        state.items.isEmpty() && state.error == null -> EmptyState(Icons.Default.Explore, stringResource(Res.string.explore_empty))
        else -> MediaGrid(layout, grid) {
            sourcedItems(state.items.filterNot { hidden.hides(it.item) }, layout, subs, names, icons, onSubscribe)
            if (state.loading) moreSkeletons(layout)
            else if (state.cursor != null) loadMore(auto, state.items.size, { view.loadMore?.invoke() }, busy = { view.source != EXPLORE_ALL && library.sourceBusy(view.source) })
        }
    }
}
