package io.gitlab.marcosfariasdev.tyba.sharedui.queue

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One entry of the queue with the state its row draws. */
internal class QueueRow(val entry: QueueEntry, val ui: MediaItemUi)

/**
 * What Library › Queue draws: [rows] is null until the first query answers, so the first frame is a skeleton and not "the queue is empty"; [confirmClear] is the open Clear
 * dialog; [hiddenBy] is the setting that hides every stored row, when one does.
 */
@Immutable
internal data class QueueUiState(val rows: List<QueueRow>? = null, val confirmClear: Boolean = false, val hiddenBy: HiddenBy? = null) {
    /** The entries in queue order, null until the first query answers. */
    val entries: List<QueueEntry>? = rows?.map { it.entry }
}

/**
 * The Queue section's state over [queue] (docs/ui.md), with what [player] plays now; the open Clear dialog lives in [handle], so it survives
 * process death.
 */
internal class QueueViewModel(
    private val queue: QueueRepository,
    private val handle: SavedStateHandle,
    actions: ItemActions,
    gate: ContentGateUseCase,
    private val prefs: PrefStore,
    player: PlayerController,
) : ViewModel() {
    private val confirmClear = handle.getMutableStateFlow(CONFIRM_CLEAR, false)

    /** What an item's menu does in the rows. */
    val menu: ItemMenuEvents = actions.menuEvents()

    /** What plays now, shown beside the queue or as its row. */
    val nowPlaying: StateFlow<NowPlaying?> = player.nowPlaying

    val uiState: StateFlow<QueueUiState> = combine(queue.queue(), confirmClear, gate.hiddenBy(StoredList.Queue)) { list, confirm, hidden ->
        // why: the queue's rows never showed a watched mark, a progress bar or a pinned thumbnail, so none is looked up for them
        QueueUiState(list.map { QueueRow(it, MediaItemUi(it.toPlayItem())) }, confirm, hidden)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), QueueUiState(confirmClear = confirmClear.value))

    fun askClear(ask: Boolean) {
        confirmClear.value = ask
    }

    fun clearPlayed() {
        viewModelScope.launch { queue.clearPlayed() }
    }

    fun clear() {
        viewModelScope.launch { queue.clearQueue() }
    }

    fun move(id: Long, to: Int) {
        viewModelScope.launch { queue.moveInQueue(id, to) }
    }

    fun remove(id: Long) {
        viewModelScope.launch { queue.removeFromQueue(id) }
    }

    /** Removes [id] from the queue, for a swipe whose notice then offers [restore]. */
    suspend fun removeEntry(id: Long) = queue.removeFromQueue(id)

    /** Puts [entry] back at [index], where the Undo of a swipe-remove found it. */
    suspend fun restore(entry: QueueEntry, index: Int) = queue.restoreToQueue(entry, index)

    /** Marks [id] as the entry playing and hands back what to play. */
    suspend fun playFromQueue(id: Long): PlayItem? = queue.playFromQueue(id)

    /** Turns SFW mode off, the way out of a queue it emptied. */
    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }

    private companion object {
        const val CONFIRM_CLEAR = "confirmClear"

        // why: the queue keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
