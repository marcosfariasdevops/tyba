package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toViewFacets
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_top_rated
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rule_finished_chip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rule_this_month_chip
import org.jetbrains.compose.resources.stringResource

private const val TOP_SCORE = "80"

// why: every genre would bury the other lists, and any genre is one filter away
private const val GENRE_LISTS = 10

/** What a [ReadyMadeList] gathers. */
internal enum class ReadyMade { FINISHED_IN_YEAR, TOP_RATED, ADDED_THIS_MONTH, GENRE }

/**
 * A list the collection makes of itself (docs/library.md): the [works] that [query] finds, as a saved view of All works would. [value] is the id of the year, the
 * score, the month or the genre it is of.
 */
@Immutable
internal data class ReadyMadeList(val kind: ReadyMade, val value: String, val query: ViewQuery, val works: List<TrackedWork>)

/**
 * The ready-made lists that hold a work, never stored: completed in each year from the latest, top rated, added this month, then the genres with the most works.
 * They are made of what [gate] leaves, so a hidden work is in none and adds none.
 */
internal fun TrackingUiState.readyMadeLists(gate: ContentGate, facets: WorkFacets = WorkFacets(facts)): List<ReadyMadeList> {
    val works = shown(gate).rows.orEmpty()
    val held = works.map(facets::of)
    fun counts(kind: FacetKind) = held.flatMap { it.getValue(kind) }.groupingBy { it }.eachCount()
    fun list(kind: ReadyMade, value: FacetValue, sort: TrackSort = TrackSort.UPDATED, also: FacetValue? = null): ReadyMadeList? {
        val picks = listOfNotNull(also, value).fold(FacetSelection()) { all, pick -> all.include(pick, collectionFacets) }
        val query = ViewQuery(picks.toViewFacets(), sort = sort.name)
        return works.collection(query.collectionFilter(facts), sort, facets).takeIf { it.isNotEmpty() }?.let { ReadyMadeList(kind, value.id, query, it) }
    }
    val years = counts(FacetKind.FINISHED_YEAR).keys.sortedByDescending { it.id }.map { list(ReadyMade.FINISHED_IN_YEAR, it, also = statusFacet(TrackStatus.COMPLETED)) }
    val top = list(ReadyMade.TOP_RATED, FacetValue(FacetKind.SCORE, TOP_SCORE), TrackSort.SCORE)
    val added = list(ReadyMade.ADDED_THIS_MONTH, FacetValue(FacetKind.ADDED_MONTH, THIS_MONTH), TrackSort.ADDED)
    val genres = counts(FacetKind.GENRE).mostCommon(GENRE_LISTS).map { list(ReadyMade.GENRE, it) }
    return (years + top + added + genres).filterNotNull()
}

/** What My lists calls this list. */
@Composable
private fun ReadyMadeList.name(): String = when (kind) {
    ReadyMade.FINISHED_IN_YEAR -> stringResource(Res.string.rule_finished_chip, value)
    ReadyMade.TOP_RATED -> stringResource(Res.string.lists_top_rated)
    ReadyMade.ADDED_THIS_MONTH -> stringResource(Res.string.rule_this_month_chip)
    ReadyMade.GENRE -> value.replaceFirstChar { it.titlecase() }
}

/** Every list of My lists that [collection] and [gate] make ([allLists]). */
@Composable
internal fun rememberAllLists(collection: TrackingUiState, gate: ContentGate): List<WorkList>? {
    val read = collection.asListsRead()
    // why: this keeps the first of equal states, so the two below compare its works once and not each on its own
    val held = remember(read) { read }
    val facets = remember(held) { WorkFacets(held.facts) }
    val ready = remember(held, gate) { held.readyMadeLists(gate, facets) }
    val named = ready.map { it.name() to it }
    return remember(held, gate, named) { held.allLists(gate, named, facets) }
}

/**
 * This state without what no list reads. The player stores its progress every few seconds, which changes [TrackingUiState.reading] and
 * [TrackingUiState.continuing], and a search changes the picks with every key.
 */
// why: it names what is left out and not what is kept, so a new part of the state makes the lists again until someone finds that they do not read it
private fun TrackingUiState.asListsRead() = copy(
    continuing = emptyList(),
    reading = emptyMap(),
    covers = emptyMap(),
    picks = CollectionFilter(),
    draft = null,
    sort = TrackSort.UPDATED,
    stats = false,
    renaming = false,
    deleting = false,
    scales = emptyMap(),
    listing = null,
    editing = null,
    sources = emptyMap(),
)
