package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ListMark

/** What fills a list of works. */
internal enum class WorkListKind {
    /** The user, who picks its works: [WorkList.key] is the tag they carry. */
    HAND,
}

/**
 * One of the user's lists of works (docs/library.md), as My lists shows it. [key] names it among the lists of its [kind], [works] are the ones the
 * content gate leaves in it, the last changed first, and [changedAtMillis] is when it or one of them changed last.
 */
@Immutable
internal data class WorkList(val kind: WorkListKind, val key: String, val name: String, val works: List<TrackedWork>, val pinned: Boolean, val changedAtMillis: Long) {
    /** Tells it from every other list, whatever its kind. */
    val id: String get() = "$kind:$key"

    val count: Int get() = works.size

    /** The works whose covers stand for the list. */
    val covers: List<TrackedWork> get() = works.take(LIST_COVERS)
}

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

/** The user's lists as [gate] leaves them; null until the works are known. */
internal fun TrackingUiState.lists(gate: ContentGate): List<WorkList>? = rows?.let { stored -> handLists(stored, stored.filter { visibility(gate, it) != ContentVisibility.HIDE }, marks) }

/** Whether there is a hand-made list called [name], also one the content gate hides. */
internal fun TrackingUiState.hasList(name: String): Boolean = name in marks || rows.orEmpty().any { name in it.tagList }
