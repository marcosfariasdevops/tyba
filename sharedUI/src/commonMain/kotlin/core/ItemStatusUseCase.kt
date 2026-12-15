package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.upNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Item status for every list (docs/ui.md): watched, the watch progress and downloaded from history, up next from the queue, and the pinned
 * thumbnail, as one [ItemStatuses] lookup a ViewModel combines with its own items. One collector covers a whole list: history keeps one
 * shared lookup, and the pins and the queue are one query each.
 */
internal class ItemStatusUseCase(private val history: HistoryRepository, private val artwork: ArtworkRepository, private val queue: QueueRepository) {
    /** What is known about every item, kept current. */
    fun statuses(): Flow<ItemStatuses> = combine(
        history.statuses(),
        artwork.pinnedThumbnails(),
        queue.queue().map { rows -> rows.upNext().mapTo(HashSet()) { ItemKey(it.source, it.itemId) } }.distinctUntilChanged(),
    ) { statuses, pinned, queued -> ItemStatuses(statuses, pinned, queued) }

    /** What [statuses] holds before it first emits: history's statuses now, nothing pinned or queued yet; a ViewModel's initial state, so a list's watched marks are on its first frame. */
    fun statusesNow(): ItemStatuses = ItemStatuses(history.statusesNow())

    /** [items], each with what is known about it, kept current: the list a ViewModel hands its screen. */
    fun items(items: Flow<List<PlayItem>>): Flow<List<MediaItemUi>> = combine(items, statuses()) { list, statuses -> list.map(statuses::of) }
}
