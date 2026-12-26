package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem

/**
 * One media item as every list draws it (docs/ui.md): the item, its [status] (watched, the watch progress, downloaded), whether it waits
 * up next in the queue, and the thumbnail the user pinned. A destination's ViewModel builds it with [ItemStatusUseCase] and hands it to
 * `MediaEntry`, `MediaCard` or `MediaRow`.
 */
@Immutable
class MediaItemUi(
    val item: PlayItem,
    val status: ItemStatus = ItemStatus.NONE,
    /**
     * Waits up next in the queue. No card draws it yet: the item status carries it so a list's ViewModel needs no second queue query once its
     * batch (#1026 to #1029) shows it.
     */
    val queued: Boolean = false,
    /** The image the user pinned for the item (docs/library.md), drawn instead of the source's; null for the source's own. */
    val pinnedThumbnail: ByteArray? = null,
) {
    // why: the pinned image is compared by identity: one emission of the pins hands every item the same array, and comparing its bytes would read the whole image on each frame
    override fun equals(other: Any?): Boolean = this === other ||
        (other is MediaItemUi && item == other.item && status == other.status && queued == other.queued && pinnedThumbnail === other.pinnedThumbnail)

    override fun hashCode(): Int = ((item.hashCode() * HASH_PRIME + status.hashCode()) * HASH_PRIME + queued.hashCode()) * HASH_PRIME + (pinnedThumbnail?.size ?: 0)
}

private const val HASH_PRIME = 31

/**
 * What [ItemStatusUseCase] knows about every item at one moment, for a ViewModel to look its items up in: [of] builds an item's [MediaItemUi].
 * A list the ViewModel does not hold itself (a source's page loaded by a holder) looks its items up as it draws them.
 */
@Immutable
class ItemStatuses(
    /** History's statuses by "source/itemId" ([io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository.statuses]). */
    private val statuses: Map<String, ItemStatus> = emptyMap(),
    private val pinned: Map<ItemKey, ByteArray> = emptyMap(),
    /** The items up next in the queue. */
    private val queued: Set<ItemKey> = emptySet(),
) {
    /** What is known about item [itemId] of [source]. */
    fun status(source: String, itemId: String): ItemStatus = statuses["$source/$itemId"] ?: ItemStatus.NONE

    /** [item] with what is known about it; an item nothing is known about gets the defaults. */
    fun of(item: PlayItem): MediaItemUi {
        val key = ItemKey(item.source, item.itemId)
        return MediaItemUi(item, status(item.source, item.itemId), key in queued, pinned[key])
    }

    companion object {
        /** Nothing known yet: every item gets the defaults. */
        val EMPTY: ItemStatuses = ItemStatuses()
    }
}
