package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Stable
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemFeedback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

/**
 * What an item's menu does (docs/ui.md), handed down from its destination's ViewModel: the actions [ItemActions] offers on an item in a context
 * ([offered], read only while the menu is open, #434, and [offeredNow] for its first frame), and [perform], which does one (queue, play next,
 * download, mark watched, like, hide the channel) and says what to tell. [markUnwatched] clears several items of one source as one change.
 */
@Stable
class ItemMenuEvents(
    val offered: (PlayItem, ItemContext) -> Flow<List<ItemOffer>>,
    val offeredNow: (PlayItem, ItemContext) -> List<ItemOffer>,
    val perform: suspend (PlayItem, ItemOffer) -> ItemFeedback?,
    val markUnwatched: suspend (source: String, itemIds: List<String>) -> Unit,
)

/**
 * These events for the row of [entry], an entry of several releases, each at its source as [play] gives it, of which [read] are finished: marking it finished or not acts on the
 * entry, as its row shows it, and not only on the release the row opens ([EntryTranslations.toMark]).
 */
internal fun ItemMenuEvents.ofEntry(entry: EntryTranslations, read: List<String>, play: (Item) -> PlayItem): ItemMenuEvents {
    val whole = { offers: List<ItemOffer> -> offers.map { if (it is ItemOffer.Watched) ItemOffer.Watched(on = read.isNotEmpty()) else it } }
    return ItemMenuEvents(
        { item, context -> offered(item, context).map { whole(it) } },
        { item, context -> whole(offeredNow(item, context)) },
        { item, action ->
            if (action is ItemOffer.Watched) {
                val changed = entry.toMark(finished = !action.on) { it.id in read }.map(play)
                if (action.on) changed.groupBy({ it.source }, { it.itemId }).forEach { (source, ids) -> markUnwatched(source, ids) } else changed.forEach { val _ = perform(it, action) }
                null
            } else {
                perform(item, action)
            }
        },
        markUnwatched,
    )
}

/** The menu events over these actions: a ViewModel takes [ItemActions] from Koin and hands this to its lists. */
fun ItemActions.menuEvents(): ItemMenuEvents = ItemMenuEvents(::offered, ::offeredNow, ::perform, ::markUnwatched)
