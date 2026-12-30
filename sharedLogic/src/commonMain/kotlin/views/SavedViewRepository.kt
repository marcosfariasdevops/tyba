package io.gitlab.marcosfariasdev.tyba.sharedlogic.views

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.viewMarkPref
import kotlinx.coroutines.flow.StateFlow
import kotlin.uuid.Uuid

/**
 * The saved views of the lists (docs/library.md): named choices of filters, each one settings row, so two devices that change two views keep both
 * changes and a deleted view stays deleted. No view holds results, and showing one writes nothing.
 */
public interface SavedViewRepository {
    /** The views of [surface] in the user's order, the ones not placed yet last, oldest first; the first value is the stored one. */
    public fun views(surface: ViewSurface): StateFlow<List<SavedView>>

    /** The id of the view [surface] opens with on this device; null for its default. It can name a view that is gone. */
    public fun startView(surface: ViewSurface): StateFlow<String?>

    /** The view [surface] opens with on this device, read from the store, for a list made before [startView] has loaded; null for its default or a view that is gone. */
    public suspend fun openingView(surface: ViewSurface): SavedView?

    /** Saves [query] as a new view called [name] and returns its id. */
    public suspend fun create(surface: ViewSurface, name: String, query: ViewQuery): String

    public suspend fun rename(surface: ViewSurface, id: String, name: String)

    /** Makes the view [id] ask [query]. */
    public suspend fun update(surface: ViewSurface, id: String, query: ViewQuery)

    /** Takes the picks [gone] out of the view [id] for good, but never the only ones it includes of a facet, without which it would show every value. */
    public suspend fun removeFacets(surface: ViewSurface, id: String, gone: List<ViewFacet>)

    /** Deletes the view [id], here and on every synced device. */
    public suspend fun delete(surface: ViewSurface, id: String)

    /** Puts the views in the order of [ids]. */
    public suspend fun reorder(surface: ViewSurface, ids: List<String>)

    /** Opens [surface] with the view [id] on this device from now on, or with its default for null. */
    public suspend fun setStartView(surface: ViewSurface, id: String?)

    /** Makes every view of [surface] that picks the value [from] of the facet [kind] pick [to], as its rename asks. */
    public suspend fun renameFacet(surface: ViewSurface, kind: String, from: String, to: String)

    /** Writes the new name [to] of the group [id], called [from] until now, in the Feed's views that pick it; one that knew it by a former id takes [id] too. */
    public suspend fun renameGroup(id: Long, from: String, to: String)
}

private const val VIEW_PREFIX = "view."

/** Whether the setting [key] holds a saved view. */
internal fun isSavedViewKey(key: String): Boolean = key.startsWith(VIEW_PREFIX)

/** The stored form of the view [id] of [surface]. */
internal fun savedViewPref(surface: ViewSurface, id: String): Pref<String?> = optionalStringPref("$VIEW_PREFIX${surface.key}.$id", PrefScope.SYNCED)

/** The ids of [surface]'s views in the order the user gave them, apart from the views, so a move and an edit made on two devices both hold. */
internal fun savedViewOrderPref(surface: ViewSurface): Pref<String> = stringPref("viewOrder.${surface.key}", PrefScope.SYNCED)

/** The view [surface] opens with on this device. */
internal fun startViewPref(surface: ViewSurface): Pref<String?> = optionalStringPref("${DEVICE_PREFIX}ui.startView.${surface.key}", PrefScope.DEVICE)

internal class StoredSavedViewRepository(private val prefs: PrefStore, private val groups: GroupDao, private val clock: () -> Long) : SavedViewRepository {
    override fun views(surface: ViewSurface): StateFlow<List<SavedView>> {
        val prefix = savedViewPref(surface, "").key
        return prefs.rowsState { rows ->
            val stored = rows.orEmpty()
            val order = stored[savedViewOrderPref(surface).key].orEmpty().split(ORDER_SEPARATOR)
            stored.filterKeys { it.startsWith(prefix) }
                .mapNotNull { (key, value) -> savedViewOf(key.removePrefix(prefix), value) }
                .sortedWith(compareBy({ v -> order.indexOf(v.id).takeIf { it >= 0 } ?: order.size }, { it.createdAtMillis }, { it.id }))
        }
    }

    override fun startView(surface: ViewSurface): StateFlow<String?> = prefs.prefState(startViewPref(surface))

    override suspend fun openingView(surface: ViewSurface): SavedView? {
        val id = prefs.prefValue(startViewPref(surface)) ?: return null
        return prefs.prefValue(savedViewPref(surface, id))?.let { savedViewOf(id, it) }
    }

    override suspend fun create(surface: ViewSurface, name: String, query: ViewQuery): String {
        val id = Uuid.random().toString()
        prefs.set(savedViewPref(surface, id), storedView(name.trim(), query, clock()))
        return id
    }

    override suspend fun rename(surface: ViewSurface, id: String, name: String) = edit(surface, id) { it.withViewName(name.trim()) }

    override suspend fun update(surface: ViewSurface, id: String, query: ViewQuery) = edit(surface, id) { it.withViewQuery(query) }

    override suspend fun removeFacets(surface: ViewSurface, id: String, gone: List<ViewFacet>) = edit(surface, id) { it.withoutViewFacets(gone) }

    override suspend fun delete(surface: ViewSurface, id: String) {
        prefs.set(savedViewPref(surface, id), null)
        prefs.setIf(startViewPref(surface), id, null)
        prefs.set(viewMarkPref(id), null)
    }

    override suspend fun reorder(surface: ViewSurface, ids: List<String>) = prefs.set(savedViewOrderPref(surface), ids.joinToString(ORDER_SEPARATOR))

    override suspend fun setStartView(surface: ViewSurface, id: String?) = prefs.set(startViewPref(surface), id)

    override suspend fun renameFacet(surface: ViewSurface, kind: String, from: String, to: String) = editFacets(surface, kind) { it.takeIf { f -> f.id == from }?.copy(id = to) }

    override suspend fun renameGroup(id: Long, from: String, to: String) {
        val others = groups.list().mapTo(HashSet()) { it.id.toString() } - id.toString()
        editFacets(ViewSurface.FEED, GROUP_FACET) { facet ->
            val picked = facet.id == id.toString() || (facet.id !in others && facet.name.equals(from, ignoreCase = true))
            if (picked) facet.copy(id = id.toString(), name = to) else null
        }
    }

    private suspend fun editFacets(surface: ViewSurface, kind: String, change: (ViewFacet) -> ViewFacet?) {
        val prefix = savedViewPref(surface, "").key
        for (row in prefs.storage.rows.list().filter { it.key.startsWith(prefix) }) {
            edit(surface, row.key.removePrefix(prefix)) { stored -> stored.withViewFacets(kind, change) }
        }
    }

    // why: a view another device changes between the read and the write is read again, so neither change is lost
    private suspend fun edit(surface: ViewSurface, id: String, change: (String) -> String) {
        val pref = savedViewPref(surface, id)
        do {
            val stored = prefs.prefValue(pref) ?: return
            val changed = change(stored)
        } while (changed != stored && !prefs.setIf(pref, stored, changed))
    }

    private companion object {
        const val ORDER_SEPARATOR = ","
    }
}
