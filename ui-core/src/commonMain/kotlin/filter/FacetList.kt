package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneBeside
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneMainOnly
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastExpanded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneAdaptiveInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_frequency
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_frequency_biweekly
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_frequency_daily
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_frequency_few_per_week
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_frequency_monthly
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_frequency_rarely
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_frequency_weekly
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_no_match
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_sources
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_status
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_categories
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_content_types
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The toolbar of a list narrowed by [filters] (docs/ui.md): the media families on offer as quick chips, when there are any to choose between, with the Filters
 * button, then what narrows the list as removable chips. A single media family is shown by its quick chip alone. Nothing shows while there is nothing to offer.
 * [tag] names the list in the test tags and [name] is what the list calls a value.
 */
@Composable
fun FacetFilterBar(filters: FacetFilters, state: FacetFilterState, tag: String, modifier: Modifier = Modifier, name: @Composable (FacetValue) -> String) {
    if (state.offers.isEmpty()) return
    val family = state.picks.quickFamily
    val media = state.offers[FacetKind.MEDIA].orEmpty()
    val chips = if (family == null) state.picks else state.picks.clear(FacetKind.MEDIA)
    val names = (chips.included.values + chips.excluded.values).flatten().associateWith { name(it) }
    val applied = chips.summary { names.getValue(it) }.map { AppliedFilter(it.value, it.value.slug, it.label, it.polarity == Polarity.EXCLUDE) }
    Column(modifier) {
        FilterQuickRow(
            families = media.mapNotNull { it.family },
            picked = family,
            custom = chips.included[FacetKind.MEDIA] != null || chips.excluded[FacetKind.MEDIA] != null,
            applied = applied.size,
            filtersOpen = state.draft != null,
            tag = tag,
            onPick = filters::pickMedia,
            onToggleFilters = filters::toggleEditor,
            showMedia = media.isNotEmpty(),
        )
        AppliedFilters(filters = applied, tag = tag, onRemove = filters::remove, onClear = filters::clearApplied)
    }
}

/**
 * The list [main] with the editor of its [filters] (docs/ui.md), open while [state] holds a draft: a supporting pane from an expanded [width], else the modal
 * sheet. [main] gets the width it is left. [pane] is what the list shows beside itself otherwise, under [paneTag], when it has something; the editor stands in
 * front of it. [rowModifier] adds to the row of a value.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun FacetFilteredList(
    filters: FacetFilters,
    state: FacetFilterState,
    width: Dp,
    tag: String,
    name: @Composable (FacetValue) -> String,
    rowModifier: @Composable (FacetValue) -> Modifier = { Modifier },
    pane: (@Composable () -> Unit)? = null,
    paneTag: String? = null,
    main: @Composable (Dp) -> Unit,
) {
    val open = state.draft != null
    val wide = paneSizeClass(width).atLeastExpanded
    val editor: @Composable ColumnScope.() -> Unit = { FacetFilterPanel(state, tag, filters::edit, rowModifier, name) }
    SidePaneScaffold(
        calculatePaneScaffoldDirective(paneAdaptiveInfo(width)).copy(maxHorizontalPartitions = if (wide) 2 else 1),
        if (wide && (open || pane != null)) SidePaneBeside else SidePaneMainOnly,
        tag,
        if (open) "$tag-filter-pane" else paneTag,
        Modifier.fillMaxSize(),
        main = { BoxWithConstraints(Modifier.fillMaxSize()) { main(maxWidth) } },
        side = { if (open) FilterEditorPane(tag, filters::apply, filters::reset, filters::cancel, content = editor) else pane?.invoke() },
    )
    if (open && !wide) FilterEditorSheet(tag, filters::apply, filters::reset, filters::cancel, content = editor)
}

/** The editor of [filters] as the modal sheet at every width, open while [state] holds a draft: for a page whose supporting pane holds its header. */
@Composable
fun FacetFilterSheet(filters: FacetFilters, state: FacetFilterState, tag: String, name: @Composable (FacetValue) -> String) {
    if (state.draft != null) FilterEditorSheet(tag, filters::apply, filters::reset, filters::cancel) { FacetFilterPanel(state, tag, filters::edit, { Modifier }, name) }
}

/** The body of a list's filter editor: every value on offer by facet, with what the draft says of it. */
@Composable
private fun FacetFilterPanel(
    state: FacetFilterState,
    tag: String,
    onSet: (FacetValue, Polarity?) -> Unit,
    rowModifier: @Composable (FacetValue) -> Modifier,
    name: @Composable (FacetValue) -> String,
) {
    val draft = state.draft ?: return
    state.offers.forEach { (kind, values) ->
        FacetHeader(facetTitle(kind))
        values.forEach { value ->
            val polarity = when (value) {
                in draft.included[kind].orEmpty() -> Polarity.INCLUDE
                in draft.excluded[kind].orEmpty() -> Polarity.EXCLUDE
                else -> null
            }
            FacetRow(name(value), polarity, "$tag-filter-${value.slug}", rowModifier(value)) { onSet(value, it) }
        }
    }
}

/** A list whose filters or search leave nothing, with the way back to all of it. */
@Composable
fun NoMatchState(icon: ImageVector, onClear: () -> Unit, modifier: Modifier = Modifier) = EmptyState(
    icon,
    stringResource(CoreRes.string.filter_no_match),
    modifier,
    actionLabel = stringResource(CoreRes.string.filter_clear),
    onAction = onClear,
    actionIcon = Icons.Default.ClearAll,
)

/** What names this value in a test tag. */
private val FacetValue.slug: String get() = "${kind.name.lowercase()}-$id"

/** What every list calls the facet [kind]. */
@Composable
private fun facetTitle(kind: FacetKind): String = stringResource(
    when (kind) {
        FacetKind.MEDIA -> CoreRes.string.groups_content_types
        FacetKind.GROUP -> CoreRes.string.groups_title
        FacetKind.SOURCE -> CoreRes.string.filter_sources
        FacetKind.FREQUENCY -> CoreRes.string.feed_frequency
        FacetKind.STATUS -> CoreRes.string.filter_status
        else -> CoreRes.string.groups_categories
    },
)

/** What every list calls a media family, a source of [installed] or a category; the id of any other value. */
@Composable
fun facetName(value: FacetValue, installed: List<InstalledExtension>): String = when (value.kind) {
    FacetKind.MEDIA -> value.family?.let { stringResource(it.label) } ?: value.id
    FacetKind.SOURCE -> sourceLabel(value.id, installed)
    FacetKind.SOURCE_CATEGORY -> categoryLabelOrSourceName(value.id)
    else -> value.id
}

/** What every list calls how often a source uploads. */
val UploadFrequency.label: StringResource
    get() = when (this) {
        UploadFrequency.DAILY -> CoreRes.string.feed_frequency_daily
        UploadFrequency.FEW_PER_WEEK -> CoreRes.string.feed_frequency_few_per_week
        UploadFrequency.WEEKLY -> CoreRes.string.feed_frequency_weekly
        UploadFrequency.BIWEEKLY -> CoreRes.string.feed_frequency_biweekly
        UploadFrequency.MONTHLY -> CoreRes.string.feed_frequency_monthly
        UploadFrequency.RARELY -> CoreRes.string.feed_frequency_rarely
    }
