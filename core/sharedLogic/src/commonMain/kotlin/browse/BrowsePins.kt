package io.gitlab.marcosfariasdev.tyba.sharedlogic.browse

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

/**
 * The pinned shelves and sources of Browse (docs/library.md). Those of a source that [syncs] are stored in [BrowseShelvesPref] and
 * [BrowseSourcePinsPref]. Those of any other stay on this device, in [BrowseLocalShelvesPref] and [BrowseLocalSourcePinsPref], which hold the whole
 * list so that each keeps its place in it.
 */
internal class BrowsePins(private val prefs: PrefStore, private val syncs: (sourceKey: String) -> Boolean) {
    private fun shelvesIn(rows: Map<String, String>?): List<ShelfPin>? = rows.read(BrowseShelvesPref)?.withLocal(rows.read(BrowseLocalShelvesPref)) { !syncs(it.sourceKey) }

    private fun sourcesIn(rows: Map<String, String>?): List<String> = rows.read(BrowseSourcePinsPref).withLocal(rows.read(BrowseLocalSourcePinsPref)) { !syncs(it) }

    /** The shelves once they have been read; null until the user first edits them. */
    // why: both settings come from one copy of the rows, so a change of the two is never seen by halves
    val shelves: Flow<List<ShelfPin>?> get() = prefs.prefRows.filterNotNull().map(::shelvesIn).distinctUntilChanged()

    /** [shelves] for a screen's first frame, as [PrefStore.prefState] gives a setting. */
    fun shelvesState(): StateFlow<List<ShelfPin>?> = prefs.rowsState(::shelvesIn)

    /** The pinned sources, for a screen's first frame too. */
    fun sourcesState(): StateFlow<List<String>> = prefs.rowsState(::sourcesIn)

    suspend fun setShelves(pins: List<ShelfPin>): Unit = prefs.atOnce {
        val synced = pins.filter { syncs(it.sourceKey) }
        prefs.set(BrowseLocalShelvesPref, if (synced.size == pins.size) emptyList() else pins)
        prefs.set(BrowseShelvesPref, synced)
    }

    /** Changes the pinned sources from what is stored now. */
    suspend fun editSources(change: (List<String>) -> List<String>): Unit = prefs.atOnce {
        val pins = change(prefs.prefValue(BrowseSourcePinsPref).withLocal(prefs.prefValue(BrowseLocalSourcePinsPref)) { !syncs(it) })
        val synced = pins.filter(syncs)
        prefs.set(BrowseLocalSourcePinsPref, if (synced.size == pins.size) emptyList() else pins)
        prefs.set(BrowseSourcePinsPref, synced)
    }
}

/** This synced list with the [isLocal] entries of [local], the whole list as this device last had it: each after what it followed there. */
internal fun <T> List<T>.withLocal(local: List<T>, isLocal: (T) -> Boolean): List<T> {
    val all = filterNot(isLocal).toMutableList()
    local.forEachIndexed { i, entry ->
        // why: another device may have moved or taken out what stood before it
        if (isLocal(entry)) all.add(local.take(i).asReversed().firstNotNullOfOrNull { before -> all.indexOf(before).takeIf { it >= 0 } }?.plus(1) ?: 0, entry)
    }
    return all
}
