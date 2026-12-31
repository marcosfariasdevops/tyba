package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ListMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery

/** What fills a list of works. */
internal enum class WorkListKind {
    /** The user, who picks its works: [WorkList.key] is the tag they carry. */
    HAND,

    /** A query of All works the user saved: [WorkList.key] is the id of the saved view. */
    RULES,

    /** A query of All works the collection makes of itself ([ReadyMadeList]), never stored. */
    READY,
}

/** The lists the chips of My lists show: all of them, the ones the user fills or the ones their rules fill. */
internal enum class ListFilter { ALL, HAND, RULES }

/**
 * One of the user's lists of works (docs/library.md), as My lists shows it. [key] names it among the lists of its [kind], [works] are the ones the
 * content gate leaves in it, in the list's order, and [changedAtMillis] is when it or one of them changed last. [query] is what a list by rules asks of All
 * works; a [blocked] one asks for what this device does not have, so it holds no work.
 */
@Immutable
internal data class WorkList(
    val kind: WorkListKind,
    val key: String,
    val name: String,
    val works: List<TrackedWork>,
    val pinned: Boolean,
    val changedAtMillis: Long,
    val query: ViewQuery = ViewQuery(),
    val blocked: Boolean = false,
) {
    /** Tells it from every other list, whatever its kind. */
    val id: String get() = workListId(kind, key)

    val count: Int get() = works.size

    /** The works whose covers stand for the list. */
    val covers: List<TrackedWork> get() = works.take(LIST_COVERS)
}

/** The [WorkList.id] of the list [key] of [kind]. */
internal fun workListId(kind: WorkListKind, key: String): String = "$kind:$key"

/** How many covers a list's card has room for. */
internal const val LIST_COVERS: Int = 3

/** The order of My lists; the pinned ones come first in each. */
internal enum class ListSort { CHANGED, NAME, SIZE }

/**
 * The hand-made lists: every tag on [shown], what the content gate leaves of the works [stored], and the lists [marks] keeps with no work in them. A list
 * whose works are all hidden is left out, since its name alone would tell of them.
 */
internal fun handLists(stored: List<TrackedWork>, shown: List<TrackedWork>, marks: Map<String, ListMark>): List<WorkList> {
    val used = stored.flatMapTo(HashSet()) { it.tagList }
    val works = LinkedHashMap<String, List<TrackedWork>>()
    (marks.keys - used).forEach { works[it] = emptyList() }
    shown.sortedByDescending { it.updatedAtMillis }.forEach { w -> w.tagList.forEach { works[it] = works[it].orEmpty() + w } }
    return works.map { (name, held) ->
        val mark = marks[name] ?: ListMark()
        WorkList(WorkListKind.HAND, name, name, held, mark.pinned, maxOf(mark.madeAtMillis, held.firstOrNull()?.updatedAtMillis ?: 0))
    }.inOrder(ListSort.NAME)
}

/** These lists in the order of [sort], by name where that leaves two equal. */
internal fun List<WorkList>.inOrder(sort: ListSort): List<WorkList> {
    val byName = compareBy<WorkList>({ it.name.lowercase() }, { it.name })
    return sortedWith(
        when (sort) {
            ListSort.CHANGED -> compareByDescending<WorkList> { it.changedAtMillis }.then(byName)
            ListSort.NAME -> byName
            ListSort.SIZE -> compareByDescending<WorkList> { it.count }.then(byName)
        },
    )
}

/** The lists with every word of [query] in their name, whatever its case and accents. */
internal fun List<WorkList>.named(query: String): List<WorkList> = TextSearch(query).let { search -> filter { search.matches(it.name) } }

/** These lists under the chip [filter]; all of them when they are of one sort, which has no chips. */
internal fun List<WorkList>.filledBy(filter: ListFilter): List<WorkList> {
    val (hand, rules) = partition { it.kind == WorkListKind.HAND }
    return if (filter == ListFilter.ALL || hand.isEmpty() || rules.isEmpty()) {
        this
    } else if (filter == ListFilter.HAND) {
        hand
    } else {
        rules
    }
}

/** The user's hand-made lists as [gate] leaves them, which are the ones a work is put in; null until the works are known. */
internal fun TrackingUiState.lists(gate: ContentGate): List<WorkList>? = rows?.let { stored -> handLists(stored, stored.filter { visibility(gate, it) != ContentVisibility.HIDE }, marks) }

/** Whether there is a hand-made list called [name], also one the content gate hides. */
internal fun TrackingUiState.hasList(name: String): Boolean = name in marks || rows.orEmpty().any { name in it.tagList }

/**
 * Every list of My lists as [gate] leaves them: the hand-made ones, the ones by rules and the [ready] ones with their names, but for one a saved view asks
 * already; null until the works are known.
 */
internal fun TrackingUiState.allLists(gate: ContentGate, ready: List<Pair<String, ReadyMadeList>> = emptyList(), facets: WorkFacets = WorkFacets(facts)): List<WorkList>? = lists(gate)?.let { hand ->
    val left = ready.filter { (_, list) -> views.none { it.query.shows(list.query.collectionFilter(), list.query.collectionSort()) } }
    hand + ruleLists(gate, facets) + left.map { (name, list) -> WorkList(WorkListKind.READY, "${list.kind}/${list.value}", name, list.works, pinned = false, list.works.lastChange, list.query) }
}

/** The saved views as lists. As with a hand-made list, one that finds hidden works alone is left out. */
private fun TrackingUiState.ruleLists(gate: ContentGate, facets: WorkFacets): List<WorkList> {
    val place = CollectionPlace(rows, installed, marks.keys)
    val left = shown(gate).rows.orEmpty()
    return views.mapNotNull { view ->
        val fit = place.fit(view)

        // why: without the picks that are gone the query would find more than the view was saved for
        fun List<TrackedWork>.found() = if (fit.blocked) emptyList() else collection(fit.query.collectionFilter(facts), fit.query.collectionSort(), facets)
        val works = left.found()
        if (works.isEmpty() && rows.orEmpty().found().isNotEmpty()) return@mapNotNull null
        WorkList(WorkListKind.RULES, view.id, view.name, works, view.id in pinnedRules, maxOf(view.createdAtMillis, works.lastChange), view.query, fit.blocked)
    }
}

private val List<TrackedWork>.lastChange: Long get() = maxOfOrNull { it.updatedAtMillis } ?: 0
