package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** One saved view as its list offers it: the picks of it that are [gone], the ones of those it can lose for good ([removable]), and whether this version can read it. */
@Immutable
data class SavedViewEntry(val id: String, val name: String, val gone: List<ViewFacet> = emptyList(), val readable: Boolean = true, val removable: List<ViewFacet> = emptyList()) {
    /** Whether the view shows all it was saved with. */
    val whole: Boolean get() = readable && gone.isEmpty()
}

/**
 * The saved views of a list and the one it shows ([active], docs/ui.md). [changed] says that the list no longer shows what [active] was saved with, and [blocked]
 * that it would read wider than the view asks, so it shows no items. [start] is the view the list opens with; [canSave] is false while the list shows what no
 * view can hold, and [search] is the typed search a new view may keep.
 */
@Immutable
data class SavedViewsUi(
    val entries: List<SavedViewEntry> = emptyList(),
    val active: SavedViewEntry? = null,
    val changed: Boolean = false,
    val blocked: Boolean = false,
    val start: String? = null,
    val canSave: Boolean = true,
    val search: String = "",
)

/** The stored [views] of a list with the one it opens with and the [active] one, by id. */
class StoredViews(val views: List<SavedView>, val start: String?, val active: String?)

/**
 * [stored] as its list draws it: [fit] is a view on this device, [shows] whether the list shows that view as it was saved, or its default for null, and [picks] what narrows the list now.
 * [canSave] and [search] are the list's own.
 */
fun savedViewsUi(stored: StoredViews, fit: (SavedView) -> ViewFit, shows: (SavedView?) -> Boolean, picks: List<ViewFacet>, canSave: Boolean, search: String): SavedViewsUi {
    val fits = stored.views.associate { it.id to fit(it) }
    val entries = stored.views.map { view -> fits.getValue(view.id).let { SavedViewEntry(view.id, view.name, it.gone, readable = !it.unreadable, it.removable) } }
    val active = stored.views.firstOrNull { it.id == stored.active }
    val now = active?.let { fits.getValue(it.id) }
    // why: what the user picked since counts, so a view whose group is gone shows items again once another group is picked
    val blocked = now != null && now.copy(query = ViewQuery(picks.filter { p -> now.gone.none { it.kind == p.kind && it.id == p.id } })).blocked
    return SavedViewsUi(
        entries,
        entries.firstOrNull { it.id == active?.id },
        changed = !shows(active),
        blocked = blocked,
        // why: the view can be deleted on another device, and the list then opens on its default
        start = stored.start?.takeIf { it in fits },
        canSave = canSave && !blocked,
        search = search.trim(),
    )
}

/** What a list's saved views do, over the views [repo] stores for [surface]; the list says what it shows now and how it shows a view. */
abstract class SavedViewsEvents(private val repo: SavedViewRepository, private val surface: ViewSurface, private val scope: CoroutineScope) {
    /** The stored views; the screen's state reads them through this flow, which keeps [view] current. */
    val stored: StateFlow<List<SavedView>> = repo.views(surface)

    /** Shows the view [id], or the list's default for null. */
    abstract fun open(id: String?)

    /** What the list shows now, with its search when [search] asks for it; to save it over [changing], with the picks of it the list cannot hold here. */
    protected abstract fun now(search: Boolean, changing: SavedView? = null): ViewQuery

    /** Marks the view [id] as the one the list shows, which it does already. */
    protected abstract fun shown(id: String)

    /** Takes the picks [gone], which name nothing here, off what the list shows. */
    protected abstract fun lift(gone: FacetSelection)

    /** The stored view [id]; null once it is deleted. */
    protected fun view(id: String): SavedView? = stored.value.firstOrNull { it.id == id }

    /** Saves what the list shows as a new view called [name], and shows it as that view. */
    fun save(name: String, search: Boolean) {
        val query = now(search)
        scope.launch { shown(repo.create(surface, name, query)) }
    }

    /** Makes the view [id] ask what the list shows now; its search only when it had one. */
    fun saveChanges(id: String) {
        val view = view(id)?.takeIf { it.readable } ?: return
        val query = now(search = view.query.text != null, changing = view)
        // why: a source that is gone has no name here, and the view keeps the one it was saved with
        val named = query.facets.map { f -> f.copy(name = f.name ?: view.query.facets.firstOrNull { it.kind == f.kind && it.id == f.id }?.name) }
        scope.launch { repo.update(surface, id, query.copy(facets = named)) }
    }

    /** Takes the picks [gone] out of the view [id] for good, and off the list, which shows that view. */
    fun remove(id: String, gone: List<ViewFacet>) {
        lift(gone.toFacetSelection())
        scope.launch { repo.removeFacets(surface, id, gone) }
    }

    fun rename(id: String, name: String) {
        scope.launch { repo.rename(surface, id, name) }
    }

    fun reorder(ids: List<String>) {
        scope.launch { repo.reorder(surface, ids) }
    }

    /** Opens the list with the view [id] from now on, or with its default for null. */
    fun openFirst(id: String?) {
        scope.launch { repo.setStartView(surface, id) }
    }

    /** Deletes the view [id]; the list keeps what it shows. */
    fun delete(id: String) {
        scope.launch { repo.delete(surface, id) }
    }
}

/** These picks as a saved view stores them; [name] is what a pick is called now, to name it once it is gone. */
fun FacetSelection.toViewFacets(name: (FacetValue) -> String? = { null }): List<ViewFacet> = included.values.flatten().map { it.toViewFacet(excluded = false, name(it)) } + excluded.values.flatten().map { it.toViewFacet(excluded = true, name(it)) }

private fun FacetValue.toViewFacet(excluded: Boolean, name: String?) = ViewFacet(kind.name, id, excluded, name, scope)

/** These picks without those of [gone], each as it is in it: a value left out there stays when it is included here. */
fun FacetSelection.without(gone: FacetSelection): FacetSelection = FacetSelection(included.without(gone.included), excluded.without(gone.excluded))

private fun Map<FacetKind, Set<FacetValue>>.without(gone: Map<FacetKind, Set<FacetValue>>) = mapValues { (kind, values) -> values - gone[kind].orEmpty() }.filterValues { it.isNotEmpty() }

/** The picks these facets of a saved view stand for; one of no [FacetKind] is left out. */
fun List<ViewFacet>.toFacetSelection(): FacetSelection {
    val values = mapNotNull { f -> FacetKind.entries.firstOrNull { it.name == f.kind }?.let { f.excluded to FacetValue(it, f.id, f.scope) } }
    fun side(excluded: Boolean) = values.filter { it.first == excluded }.map { it.second }.groupBy { it.kind }.mapValues { it.value.toSet() }
    return FacetSelection(side(excluded = false), side(excluded = true))
}
