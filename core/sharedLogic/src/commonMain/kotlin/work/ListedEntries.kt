package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The series whose entries are remembered, the ones listed last. */
private const val KEPT_SERIES = 200

/**
 * Which entry each item is that a source listed since the app started, whether the series is followed or not. History and the statuses go by item id alone, and an
 * entry finished on another source of its work (ADR 0030) is found by its number. Koin builds one.
 */
public class ListedEntries {
    private val listed = MutableStateFlow<Map<WorkKey, Map<String, EntryRef>>>(emptyMap())

    internal val series: StateFlow<Map<WorkKey, Map<String, EntryRef>>> = listed.asStateFlow()

    internal fun put(series: WorkKey, entries: Map<String, EntryRef>) {
        listed.update { all ->
            val known = all[series].orEmpty()
            if (entries.all { (id, entry) -> known[id] == entry }) return@update all
            val next = all - series + (series to known + entries)
            if (next.size > KEPT_SERIES) next - next.keys.first() else next
        }
    }

    internal fun entryOf(source: String, itemId: String): EntryRef? = series.value.entryOf(source, itemId)
}

internal fun Map<WorkKey, Map<String, EntryRef>>.entryOf(source: String, itemId: String): EntryRef? = entries.firstNotNullOfOrNull { (key, items) -> if (key.source == source) items[itemId] else null }
