package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Stable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemFeedback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import kotlinx.coroutines.flow.Flow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemAction as ItemOffer

/**
 * What an item's menu does (docs/ui.md), handed down from its destination's ViewModel: the actions [ItemActions] offers on an item in a context
 * ([offered], read only while the menu is open, #434, and [offeredNow] for its first frame), and [perform], which does one (queue, play next,
 * download, mark watched, like, hide the channel) and says what to tell.
 */
@Stable
internal class ItemMenuEvents(
    val offered: (PlayItem, ItemContext) -> Flow<List<ItemOffer>>,
    val offeredNow: (PlayItem, ItemContext) -> List<ItemOffer>,
    val perform: suspend (PlayItem, ItemOffer) -> ItemFeedback?,
)

/** The menu events over these actions: a ViewModel takes [ItemActions] from Koin and hands this to its lists. */
internal fun ItemActions.menuEvents(): ItemMenuEvents = ItemMenuEvents(::offered, ::offeredNow, ::perform)
