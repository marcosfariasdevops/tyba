package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.ActiveViewChip
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.AppliedFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.AppliedFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetRow
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterQuickRow
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsButton
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.label
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.summary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_filter_status
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tags
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_sources
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_content_types
import org.jetbrains.compose.resources.stringResource

/** The start of every test tag of the collection's filters. */
internal const val COLLECTION_TAG = "collection"

/**
 * The collection's toolbar (docs/ui.md): the media families of [offers] as quick chips, when there are any to choose between, with the Filters button, then what
 * narrows the list as removable chips. A single media family is shown by its quick chip alone. [type] words the statuses, [installed] names the sources, and
 * [views] is the picker of the saved views for the button before Filters, null where the bar's overflow has them; [active] names the view shown among the
 * applied filters. All works alone has views.
 */
@Composable
internal fun CollectionFilterBar(
    offers: Map<FacetKind, List<FacetValue>>,
    picks: FacetSelection,
    type: ContentType?,
    installed: List<InstalledExtension>,
    filtersOpen: Boolean,
    onPickMedia: (FeedKind?) -> Unit,
    onToggleFilters: () -> Unit,
    onRemove: (FacetValue) -> Unit,
    onClear: () -> Unit,
    views: SavedViewsPicker? = null,
    active: SavedViewsPicker? = views,
) {
    val family = picks.singleFamily
    val media = offers[FacetKind.MEDIA].orEmpty()
    val applied = appliedFilters(if (family == null) picks else picks.clear(FacetKind.MEDIA), type, installed)
    Column {
        FilterQuickRow(
            families = media.mapNotNull { it.family },
            picked = family,
            custom = family == null && picks.only(FacetKind.MEDIA).activeCount > 0,
            applied = applied.size,
            filtersOpen = filtersOpen,
            tag = COLLECTION_TAG,
            onPick = onPickMedia,
            onToggleFilters = onToggleFilters,
            showMedia = media.isNotEmpty(),
            views = views?.let { { SavedViewsButton(it) } },
        )
        AppliedFilters(applied, COLLECTION_TAG, onRemove, onClear, view = active?.takeIf { it.views.active != null }?.let { { ActiveViewChip(it) } })
        if (active != null) SavedViewNotice(active.views)
    }
}

@Composable
private fun appliedFilters(picks: FacetSelection, type: ContentType?, installed: List<InstalledExtension>): List<AppliedFilter<FacetValue>> {
    val names = (picks.included.values + picks.excluded.values).flatten().associateWith { it.name(type, installed) }
    return picks.summary { names.getValue(it) }.map { AppliedFilter(it.value, "${it.value.kind.slug}-${it.value.id}", it.label, it.polarity == Polarity.EXCLUDE) }
}

/** The body of the collection's filter editor: every value of [offers] by facet, with what [draft] says of it; [onSet] stages a choice. */
@Composable
internal fun CollectionFilterPanel(offers: Map<FacetKind, List<FacetValue>>, draft: FacetSelection, type: ContentType?, installed: List<InstalledExtension>, onSet: (FacetValue, Polarity?) -> Unit) {
    offers.forEach { (kind, values) ->
        FacetHeader(stringResource(kind.title))
        values.forEach { value ->
            val polarity = when (value) {
                in draft.included[kind].orEmpty() -> Polarity.INCLUDE
                in draft.excluded[kind].orEmpty() -> Polarity.EXCLUDE
                else -> null
            }
            FacetRow(value.name(type, installed), polarity, "$COLLECTION_TAG-filter-${kind.slug}-${value.id}") { onSet(value, it) }
        }
    }
}

private val FacetKind.title get() = when (this) {
    FacetKind.MEDIA -> CoreRes.string.groups_content_types
    FacetKind.STATUS -> Res.string.tracking_filter_status
    FacetKind.SOURCE -> CoreRes.string.filter_sources
    else -> Res.string.tracking_tags
}

/** What names this facet in a test tag. */
private val FacetKind.slug: String get() = when (this) {
    FacetKind.MEDIA -> "media"
    FacetKind.STATUS -> "status"
    FacetKind.SOURCE -> "source"
    else -> "tag"
}

private val FacetValue.family: FeedKind? get() = FeedKind.entries.firstOrNull { it.name == id }

/** What the collection calls this value of one of its facets. */
@Composable
private fun FacetValue.name(type: ContentType?, installed: List<InstalledExtension>): String = when (kind) {
    FacetKind.MEDIA -> family?.let { stringResource(it.label) } ?: id
    FacetKind.STATUS -> TrackStatus.entries.firstOrNull { it.name == id }?.let { trackStatusLabel(it, type) } ?: id
    FacetKind.SOURCE -> sourceLabel(id, installed)
    else -> id
}
