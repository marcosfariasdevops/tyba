package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.finishedYear
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.yearMonth

/** The facets a list by rules has beside the media, the status, the tags and the source (docs/library.md), in the order the editor shows them. */
internal val ruleFacets = listOf(FacetKind.GENRE, FacetKind.SCORE, FacetKind.FINISHED_YEAR, FacetKind.ADDED_YEAR, FacetKind.ADDED_MONTH)

/** The id of the [FacetKind.ADDED_MONTH] that is always the current one. */
internal const val THIS_MONTH: String = "~this-month"

// why: a source's tags stand in for its genres, and a library can hold hundreds of them
private const val MOST_GENRES = 30

private const val LEAST_SCORE_OFFERED = 50

private val scoreSteps = 10..100 step 10

/** What the rows do not say of the saved works: the [genres] of each, by source and work id, and what [today] is in [zone]. With no [today], no work is of this month. */
@Immutable
internal data class CollectionFacts(val genres: Map<SubKey, List<String>> = emptyMap(), val today: LocalDate? = null, val zone: TimeZone = systemTimeZone()) {
    /** The values [work] has of each of the [ruleFacets]: every score it reaches, and its month also as [THIS_MONTH] while it is. */
    fun facetsOf(work: TrackedWork): Map<FacetKind, Set<FacetValue>> {
        val added = localDateOf(work.addedAtMillis, zone)
        return ruleFacets.associateWith { kind ->
            val ids = when (kind) {
                FacetKind.GENRE -> genres[SubKey(work.source, work.seriesId)].orEmpty().map(::genreId)
                FacetKind.SCORE -> scoreSteps.filter { it <= (work.score ?: 0) }.map { it.toString() }
                FacetKind.FINISHED_YEAR -> listOfNotNull(work.finishedYear?.toString())
                FacetKind.ADDED_YEAR -> listOf(added.year.toString())
                else -> listOfNotNull(added.yearMonth.toString(), THIS_MONTH.takeIf { added.yearMonth == today?.yearMonth })
            }
            ids.mapTo(LinkedHashSet()) { FacetValue(kind, it) }
        }
    }
}

/** Whether these picks need [CollectionFacts] that a row does not hold. */
internal val FacetSelection.asksFacts: Boolean get() = listOf(included, excluded).any { side -> FacetKind.GENRE in side || FacetKind.ADDED_MONTH in side }

// why: sources spell one genre in several cases, and nothing else about their names is known to be the same thing
private fun genreId(name: String): String = name.trim().lowercase()

/** The month [id] of [FacetKind.ADDED_MONTH] names; null for [THIS_MONTH] and what is no month. */
internal fun monthOf(id: String): YearMonth? = YearMonth.Formats.ISO.parseOrNull(id)

/** Whether [id] is a value this one of the [ruleFacets] can have. */
internal fun FacetKind.isRule(id: String): Boolean = when (this) {
    FacetKind.GENRE -> id.isNotEmpty() && id == genreId(id)
    FacetKind.SCORE -> scoreSteps.any { it.toString() == id }
    FacetKind.ADDED_MONTH -> id == THIS_MONTH || monthOf(id) != null
    else -> id.toIntOrNull()?.toString() == id
}

/**
 * The values of the [ruleFacets] that tell the [works] apart by [facts], with the ones of [picks]: the genres by name, the most common ones only, and the scores,
 * years and months from the highest. A value every work has is left out.
 */
internal fun ruleOffers(works: List<TrackedWork>, picks: List<FacetSelection>, facts: CollectionFacts): Map<FacetKind, List<FacetValue>> {
    val held = works.map(facts::facetsOf)
    return ruleFacets.associateWith { kind ->
        val counts = held.flatMap { it.getValue(kind) }.groupingBy { it }.eachCount().filterValues { it < works.size }
        val offered = when (kind) {
            FacetKind.GENRE -> counts.mostCommon(MOST_GENRES)
            FacetKind.SCORE -> counts.keys.filter { it.id.toInt() >= LEAST_SCORE_OFFERED }
            else -> counts.keys
        }
        val picked = picks.flatMap { it.included[kind].orEmpty() + it.excluded[kind].orEmpty() }
        val all = (offered + picked).distinct()
        when (kind) {
            FacetKind.GENRE -> all.sortedBy { it.id }

            FacetKind.SCORE -> all.sortedByDescending { it.id.toIntOrNull() ?: 0 }

            // why: "~" sorts after every digit, so this month comes before the months by date
            else -> all.sortedByDescending { it.id }
        }
    }.filterValues { it.isNotEmpty() }
}

/** The [n] values most works have, the most first and by name where they tie. */
internal fun Map<FacetValue, Int>.mostCommon(n: Int): List<FacetValue> = entries.sortedWith(compareByDescending<Map.Entry<FacetValue, Int>> { it.value }.thenBy { it.key.id }).take(n).map { it.key }
