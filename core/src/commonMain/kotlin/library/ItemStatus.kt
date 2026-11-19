package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What every list shows on an item: watched (finished), the watch progress bar, the downloaded badge. */
public data class ItemStatus(val watched: Boolean = false, val progress: Float? = null, val downloaded: Boolean = false) {
    public companion object { public val NONE: ItemStatus = ItemStatus() }
}

/** 1f when finished; position/duration when both are known and position > 0; else null. */
public fun watchProgress(finished: Boolean, positionMillis: Long, durationMillis: Long?): Float? = when {
    finished -> 1f
    durationMillis != null && durationMillis > 0 && positionMillis > 0 -> (positionMillis.toFloat() / durationMillis).coerceIn(0f, 1f)
    else -> null
}

/** One item's status; emits on change only. Backed by one shared lookup for the whole Library (history + downloads), so a list of cards runs two queries, not two per card. */
public fun Library.itemStatus(source: String, itemId: String): Flow<ItemStatus> {
    val key = "$source/$itemId"
    return itemStatuses.map { it[key] ?: ItemStatus.NONE }.distinctUntilChanged()
}

/** The current value of [itemStatus] without waiting (the first frame of a card). */
public fun Library.itemStatusNow(source: String, itemId: String): ItemStatus = itemStatuses.value["$source/$itemId"] ?: ItemStatus.NONE
