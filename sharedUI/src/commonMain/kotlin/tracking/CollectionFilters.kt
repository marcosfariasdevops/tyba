package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedMonthYear
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.AppliedFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.AppliedFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Choice
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.ChoiceChips
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetPanel
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.SavedViewsPicker
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.family
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.label
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.slug
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.summary
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toFacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rule_added_chip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rule_finished_chip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rule_score_chip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rule_score_least
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rule_this_month
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rule_this_month_chip
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import org.jetbrains.compose.resources.stringResource

/** The start of every test tag of the collection's filters. */
internal const val COLLECTION_TAG = "collection"

/**
 * The [statuses] of a list of the collection (docs/library.md) as quick chips in the words of [type], each with its number of works from [counts] where given, the single one of [picks] picked, with [action] after them.
 */
@Composable
internal fun CollectionStatusChips(statuses: List<TrackStatus>, counts: Map<TrackStatus, Int>?, picks: FacetSelection, type: ContentType?, onPick: (TrackStatus?) -> Unit, action: (@Composable () -> Unit)? = null) {
    val margin = LocalGridMargin.current
    val single = picks.singleStatus
    // why: an icon button is 48dp around a 24dp icon, so this puts the icon under the last one of the bar
    Row(Modifier.fillMaxWidth().padding(end = if (action == null) 0.dp else (margin - 12.dp).coerceAtLeast(0.dp)), verticalAlignment = Alignment.CenterVertically) {
        val choices = listOf(Choice<TrackStatus?>(null, stringResource(CoreRes.string.feed_kind_all), "$COLLECTION_TAG-status-all", counts?.values?.sum(), Icons.Outlined.VideoLibrary)) + statuses.map { Choice(it, trackStatusLabel(it, type), "$COLLECTION_TAG-status-${it.name}", counts?.let { c -> c[it] ?: 0 }, it.icon) }
        // why: several statuses, or one left out, are no single choice, so no chip reads as picked and the chips below say what holds
        val custom = single == null && picks.only(FacetKind.STATUS).activeCount > 0
        ChoiceChips(choices, single, onPick, Modifier.weight(1f), startMargin = margin, endMargin = if (action == null) margin else Spacing.xs, custom = custom)
        action?.invoke()
    }
}

/**
 * What else narrows a list of the collection, as removable chips under its bar. A single status is shown by its quick chip alone. [installed] names the sources, and
 * [views] is the picker of the saved views, which All works alone has: the one it shows is the first of the chips.
 */
@Composable
internal fun CollectionAppliedFilters(picks: FacetSelection, type: ContentType?, installed: List<InstalledExtension>, onRemove: (FacetValue) -> Unit, onClear: () -> Unit, views: SavedViewsPicker? = null) {
    AppliedFilters(appliedFilters(picks.besideChips(), type, installed), COLLECTION_TAG, onRemove, onClear, view = views)
    if (views != null) SavedViewNotice(views.views)
}

/** These picks without the single status a quick chip shows. */
internal fun FacetSelection.besideChips(): FacetSelection = if (singleStatus == null) this else clear(FacetKind.STATUS)

@Composable
private fun appliedFilters(picks: FacetSelection, type: ContentType?, installed: List<InstalledExtension>): List<AppliedFilter<FacetValue>> {
    val names = (picks.included.values + picks.excluded.values).flatten().associateWith { it.chipName(type, installed) }
    return picks.summary { names.getValue(it) }.map { AppliedFilter(it.value, it.value.slug, it.label, it.polarity == Polarity.EXCLUDE) }
}

/** What [query] asks of the saved works in words, to read on in a sentence: a tag, a source and a search keep the spelling they have. */
@Composable
internal fun rulesText(query: ViewQuery, type: ContentType?, installed: List<InstalledExtension>): String {
    val picks = appliedFilters(query.facets.toFacetSelection(), type, installed).map { filter ->
        val label = filter.label()
        if (!filter.excluded && filter.choice.kind in setOf(FacetKind.WORK_TAG, FacetKind.SOURCE)) label else label.replaceFirstChar { it.lowercase() }
    }
    return (picks + listOfNotNull(query.text?.let { "“$it”" })).joinToString()
}

/** The body of the collection's filter editor: every value of [offers] by facet, with what [draft] says of it. A tap stages what [tap] says through [onSet]. */
@Composable
internal fun CollectionFilterPanel(offers: Map<FacetKind, List<FacetValue>>, draft: FacetSelection, tap: Polarity, type: ContentType?, installed: List<InstalledExtension>, onSet: (FacetValue, Polarity?) -> Unit) = FacetPanel(offers, draft, tap, COLLECTION_TAG, onSet) { it.name(type, installed) }

/** What the collection calls this value of one of its facets. */
@Composable
internal fun FacetValue.name(type: ContentType?, installed: List<InstalledExtension>): String = when (kind) {
    FacetKind.MEDIA -> family?.let { stringResource(it.label) } ?: id
    FacetKind.STATUS -> TrackStatus.entries.firstOrNull { it.name == id }?.let { trackStatusLabel(it, type) } ?: id
    FacetKind.SOURCE -> sourceLabel(id, installed)
    else -> ruleName()
}

/** What a chip of its own calls this value, with no title over it to say what a year or a number is of. */
@Composable
private fun FacetValue.chipName(type: ContentType?, installed: List<InstalledExtension>): String = when {
    kind == FacetKind.SCORE -> stringResource(Res.string.rule_score_chip, scoreText)
    kind == FacetKind.FINISHED_YEAR -> stringResource(Res.string.rule_finished_chip, id)
    kind == FacetKind.ADDED_MONTH && id == THIS_MONTH -> stringResource(Res.string.rule_this_month_chip)
    kind == FacetKind.ADDED_YEAR || kind == FacetKind.ADDED_MONTH -> stringResource(Res.string.rule_added_chip, ruleName())
    else -> name(type, installed)
}

@Composable
private fun FacetValue.ruleName(): String = when {
    kind == FacetKind.GENRE -> id.replaceFirstChar { it.titlecase() }
    kind == FacetKind.SCORE -> stringResource(Res.string.rule_score_least, scoreText)
    kind == FacetKind.ADDED_MONTH && id == THIS_MONTH -> stringResource(Res.string.rule_this_month)
    kind == FacetKind.ADDED_MONTH -> monthOf(id)?.let { localizedMonthYear(it.firstDay) } ?: id
    else -> id
}

/** The score of this value of [FacetKind.SCORE] out of ten, the scale mixed media show in. */
private val FacetValue.scoreText: String get() = id.toIntOrNull()?.let { ScoreScale.POINT_10.format(it) } ?: id
