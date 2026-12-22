package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Stable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemFeedback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

/**
 * What an item's menu does (docs/ui.md), handed down from its destination's ViewModel: the actions [ItemActions] offers on an item in a context
 * ([offered], read only while the menu is open, #434, and [offeredNow] for its first frame), and [perform], which does one (queue, play next,
 * download, mark watched, like, hide the channel) and says what to tell.
 */
@Stable
class ItemMenuEvents(
    val offered: (PlayItem, ItemContext) -> Flow<List<ItemOffer>>,
    val offeredNow: (PlayItem, ItemContext) -> List<ItemOffer>,
    val perform: suspend (PlayItem, ItemOffer) -> ItemFeedback?,
)

/**
 * These events for the row of [entry], an entry of several releases on [source] of which [read] are finished: marking it finished or not acts on the
 * entry, as its row shows it, and not only on the release the row opens ([EntryTranslations.toMark]).
 */
internal fun ItemMenuEvents.ofEntry(source: String, entry: EntryTranslations, read: List<String>): ItemMenuEvents {
    val whole = { offers: List<ItemOffer> -> offers.map { if (it is ItemOffer.Watched) ItemOffer.Watched(on = read.isNotEmpty()) else it } }
    return ItemMenuEvents(
        { item, context -> offered(item, context).map { whole(it) } },
        { item, context -> whole(offeredNow(item, context)) },
        { item, action ->
            if (action is ItemOffer.Watched) {
                entry.toMark(finished = !action.on) { it.id in read }.forEach { perform(it.toPlayItem(source), action) }
                null
            } else {
                perform(item, action)
            }
        },
    )
}

/** The menu events over these actions: a ViewModel takes [ItemActions] from Koin and hands this to its lists. */
fun ItemActions.menuEvents(): ItemMenuEvents = ItemMenuEvents(::offered, ::offeredNow, ::perform)
