package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.listFamily
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilterBar
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilteredList
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetRows
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.facetName
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.familyFacet
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_results_loaded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_sr_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_busy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.browse_load_more
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The values the filters of a search's results know this result by. */
private fun SourcedItem.facets(): List<FacetValue> = listOf(
    familyFacet(item.type.listFamily(series = item.entry != null || item.kind == ItemKind.SERIES, item.kind)),
    FacetValue(FacetKind.SOURCE, key),
)

/** What the filters leave of the results loaded so far: [rows] of [loaded], with [narrowed] while a filter is on. */
internal class LoadedResults(val rows: List<SourcedItem>, val loaded: Int, val narrowed: Boolean)

/**
 * A search's results [loaded] so far under their [filters] (docs/ui.md), as [content] draws them in the width it is given. A source takes no filter and no order,
 * so nothing here is sent to one: the filters offer what the loaded results hold and narrow those alone. [keys] order the sources, called by [names].
 * While the results are still [growing] the filters' row keeps its place, though there is nothing to choose between yet.
 */
@Composable
internal fun FilteredResults(
    loaded: List<SourcedItem>,
    keys: List<String>,
    names: Map<String, String>,
    filters: FacetFilters,
    width: Dp,
    growing: Boolean = false,
    content: @Composable (LoadedResults, Dp) -> Unit,
) {
    val picked by filters.state.collectAsStateWithLifecycle(filters.now)
    val facets = remember(loaded) { FacetRows(loaded, SourcedItem::facets) }
    val state = facets.offered(picked, mapOf(FacetKind.SOURCE to keys))
    val name: @Composable (FacetValue) -> String = { if (it.kind == FacetKind.SOURCE) names[it.id] ?: it.id else facetName(it, emptyList()) }
    FacetFilteredList(filters, state, width, "results", name = name) { mainWidth ->
        Column(Modifier.fillMaxSize()) {
            // why: the second source to answer brings the filters, which would push down what the first one shows
            if (growing && state.offers.isEmpty()) Spacer(Modifier.minimumInteractiveComponentSize())
            FacetFilterBar(filters, state, "results", name = name)
            content(LoadedResults(facets.narrowed(state.picks), loaded.size, state.picks.activeCount > 0), mainWidth)
        }
    }
}

/** How many of the loaded results the filters leave: never a count of what the sources hold. */
@Composable
internal fun LoadedCount(results: LoadedResults, modifier: Modifier = Modifier) = Text(
    pluralStringResource(Res.plurals.browse_results_loaded, results.loaded, results.rows.size, results.loaded),
    modifier.testTag("results-loaded"),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/**
 * The end of results that a filter narrows: a button that loads the next page. A filter that leaves few rows keeps the end of the list in view, which would
 * ask the sources for page after page, so the next one waits for a press. [end] is the list's: with more pages to come, none means that one is loading.
 */
internal fun LazyGridScope.narrowedTail(end: ListEnd, onLoadMore: () -> Unit) = item(key = "more", span = { GridItemSpan(maxLineSpan) }, contentType = "more") {
    Box(Modifier.fillMaxWidth().padding(Spacing.md), contentAlignment = Alignment.Center) {
        TextButton(onLoadMore, Modifier.testTag("results-load-more"), enabled = end != ListEnd.NONE) {
            Text(
                stringResource(
                    when (end) {
                        ListEnd.NONE -> CoreRes.string.a11y_sr_loading
                        ListEnd.BUSY -> CoreRes.string.autoload_busy
                        ListEnd.AUTO, ListEnd.BUTTON -> CoreRes.string.browse_load_more
                    },
                ),
            )
        }
    }
}
