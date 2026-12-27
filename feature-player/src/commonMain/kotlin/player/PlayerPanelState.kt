package io.gitlab.marcosfariasdev.tyba.sharedui.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem

/** Autoplay as the panels switch it (docs/player.md): whether it is [on], and [onChange] to store it. */
class AutoplaySwitch(val on: Boolean, val onChange: (Boolean) -> Unit)

/** The queue as the player's panels show it (docs/player.md): its [entries], and what a panel does to them. */
class PlayerQueue(
    val entries: List<QueueEntry>,
    val onPlay: (QueueEntry) -> Unit,
    val onClearPlayed: () -> Unit,
    val onClear: () -> Unit,
    val onMove: (Long, Int) -> Unit,
    val onRemove: (Long) -> Unit,
    /** Puts an entry back at the index it was removed from. */
    val onRestore: (QueueEntry, Int) -> Unit,
    /** Puts what is up next in a random order and returns the order it had, for [onOrder] to undo it. */
    val onShuffle: suspend () -> List<Long> = { emptyList() },
    val onOrder: suspend (List<Long>) -> Unit = {},
    /** The switch over the lists whose next item autoplay starts; null during a watch together session, which has its own. */
    val autoplay: AutoplaySwitch? = null,
)

/** The playing item's bookmarks (docs/player.md) and what the side panel does to them: add one here, edit a note, delete one. */
class PlayerBookmarks(
    val list: List<Bookmark>,
    val onAdd: () -> Unit,
    val onNote: (Long, String) -> Unit,
    val onDelete: (Long) -> Unit,
)

/** What the Parts tab shows done: the watched [entries] of a series by item id, the [parts] heard by part id, and how a chapter is marked heard (docs/library.md). */
class PartsDone(
    val entries: Map<String, HistoryEntry>,
    val parts: Map<String, PartProgress>,
    val onHeard: (PlayItem, Part, Boolean) -> Unit,
)

/**
 * The creator's channel under the video (docs/player.md): the [subscriptions] (null until they load), the channels the item credits ([targets], its
 * linked copies' too once they load), the channel the Subscribe dialog is open for with the [groups] it offers (null while they load), and what the row does.
 */
class PlayerChannel(
    val subscriptions: List<Subscription>?,
    val targets: List<ChannelTarget> = emptyList(),
    val subscribing: ChannelTarget? = null,
    val groups: GroupedSubscriptions? = null,
    val onSubscribing: (ChannelTarget?) -> Unit = {},
    val onSubscribe: suspend (ChannelTarget, Set<Long>, List<String>) -> Unit = { _, _, _ -> },
    val onUnsubscribe: (ChannelTarget) -> Unit = {},
)
