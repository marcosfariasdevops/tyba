package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneDirective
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_added_month
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_added_year
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_category
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_confidence
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_finished_year
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_genre
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_group
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_no_match
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_score
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_status
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_tag
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_type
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
            shownMedia = chips.shownMedia,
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
 * sheet. [main] gets the width it is left, and [onRoom] hears it too, for a View in the page's bar. [pane] is what the list shows beside itself otherwise,
 * under [paneTag], when it has something; the editor stands in front of it. [chipModifier] adds to the chip of a value.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun FacetFilteredList(
    filters: FacetFilters,
    state: FacetFilterState,
    width: Dp,
    tag: String,
    name: @Composable (FacetValue) -> String,
    chipModifier: @Composable (FacetValue) -> Modifier = { Modifier },
    pane: (@Composable () -> Unit)? = null,
    paneTag: String? = null,
    onRoom: (Dp) -> Unit = {},
    main: @Composable (Dp) -> Unit,
) {
    val open = state.draft != null
    val wide = paneSizeClass(width).atLeastExpanded
    val density = LocalDensity.current
    var tap by rememberFilterTap(open)
    val editor: @Composable ColumnScope.() -> Unit = { state.draft?.let { FacetPanel(state.offers, it, tap, tag, filters::edit, chipModifier, name) } }
    SidePaneScaffold(
        paneDirective(paneAdaptiveInfo(width), partitions = if (wide) 2 else 1),
        if (wide && (open || pane != null)) SidePaneBeside else SidePaneMainOnly,
        tag,
        if (open) "$tag-filter-pane" else paneTag,
        Modifier.fillMaxSize(),
        main = { BoxWithConstraints(Modifier.fillMaxSize().onSizeChanged { onRoom(with(density) { it.width.toDp() }) }) { main(maxWidth) } },
        side = { if (open) FilterEditorPane(tag, tap, { tap = it }, filters::apply, filters::reset, filters::cancel, content = editor) else pane?.invoke() },
    )
    if (open && !wide) FilterEditorSheet(tag, tap, { tap = it }, filters::apply, filters::reset, filters::cancel, content = editor)
}

/** The editor of [filters] as the modal sheet at every width, open while [state] holds a draft: for a page whose supporting pane holds its header. */
@Composable
fun FacetFilterSheet(filters: FacetFilters, state: FacetFilterState, tag: String, name: @Composable (FacetValue) -> String) {
    var tap by rememberFilterTap(state.draft != null)
    val draft = state.draft ?: return
    FilterEditorSheet(tag, tap, { tap = it }, filters::apply, filters::reset, filters::cancel) { FacetPanel(state.offers, draft, tap, tag, filters::edit, name = name) }
}

/** The body of a list's filter editor: every value of [offers] by facet, with what [draft] says of it. A tap stages what [tap] says through [onSet]. */
@Composable
fun FacetPanel(
    offers: Map<FacetKind, List<FacetValue>>,
    draft: FacetSelection,
    tap: Polarity,
    tag: String,
    onSet: (FacetValue, Polarity?) -> Unit,
    chipModifier: @Composable (FacetValue) -> Modifier = { Modifier },
    name: @Composable (FacetValue) -> String,
) = offers.forEach { (kind, values) ->
    FacetGroup(facetTitle(kind)) {
        values.forEach { value ->
            val polarity = when (value) {
                in draft.included[kind].orEmpty() -> Polarity.INCLUDE
                in draft.excluded[kind].orEmpty() -> Polarity.EXCLUDE
                else -> null
            }
            FacetValueChip(name(value), polarity, tap, "$tag-filter-${value.slug}", chipModifier(value)) { onSet(value, it) }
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
val FacetValue.slug: String get() = "${if (kind == FacetKind.WORK_TAG) "tag" else kind.name.lowercase()}-$id"

/** What every list calls the facet [kind]. */
@Composable
fun facetTitle(kind: FacetKind): String = stringResource(
    when (kind) {
        FacetKind.MEDIA -> CoreRes.string.filter_type
        FacetKind.GROUP -> CoreRes.string.filter_group
        FacetKind.SOURCE -> CoreRes.string.filter_source
        FacetKind.FREQUENCY -> CoreRes.string.feed_frequency
        FacetKind.STATUS -> CoreRes.string.filter_status
        FacetKind.WORK_TAG -> CoreRes.string.filter_tag
        FacetKind.GENRE -> CoreRes.string.filter_genre
        FacetKind.SCORE -> CoreRes.string.filter_score
        FacetKind.FINISHED_YEAR -> CoreRes.string.filter_finished_year
        FacetKind.ADDED_YEAR -> CoreRes.string.filter_added_year
        FacetKind.ADDED_MONTH -> CoreRes.string.filter_added_month
        FacetKind.CONFIDENCE -> CoreRes.string.filter_confidence
        else -> CoreRes.string.filter_category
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
