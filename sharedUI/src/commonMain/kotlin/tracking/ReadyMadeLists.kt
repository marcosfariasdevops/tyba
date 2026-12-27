package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSort
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.toViewFacets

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
internal fun TrackingUiState.readyMadeLists(gate: ContentGate): List<ReadyMadeList> {
    val works = shown(gate).rows.orEmpty()
    val held = works.map(facts::facetsOf)
    fun counts(kind: FacetKind) = held.flatMap { it.getValue(kind) }.groupingBy { it }.eachCount()
    fun list(kind: ReadyMade, value: FacetValue, sort: TrackSort = TrackSort.UPDATED, also: FacetValue? = null): ReadyMadeList? {
        val picks = listOfNotNull(also, value).fold(FacetSelection()) { all, pick -> all.include(pick, collectionFacets) }
        val query = ViewQuery(picks.toViewFacets(), sort = sort.name)
        return works.collection(query.collectionFilter(facts), sort).takeIf { it.isNotEmpty() }?.let { ReadyMadeList(kind, value.id, query, it) }
    }
    val years = counts(FacetKind.FINISHED_YEAR).keys.sortedByDescending { it.id }.map { list(ReadyMade.FINISHED_IN_YEAR, it, also = statusFacet(TrackStatus.COMPLETED)) }
    val top = list(ReadyMade.TOP_RATED, FacetValue(FacetKind.SCORE, TOP_SCORE), TrackSort.SCORE)
    val added = list(ReadyMade.ADDED_THIS_MONTH, FacetValue(FacetKind.ADDED_MONTH, THIS_MONTH), TrackSort.ADDED)
    val genres = counts(FacetKind.GENRE).mostCommon(GENRE_LISTS).map { list(ReadyMade.GENRE, it) }
    return (years + top + added + genres).filterNotNull()
}
