package io.gitlab.marcosfariasdev.tyba.sharedui.queue

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.QueueRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What Library › Queue draws: [entries] is null until the first query answers, so the first frame is a skeleton and not "the queue is empty"; [confirmClear] is the open Clear dialog. */
internal data class QueueUiState(val entries: List<QueueEntry>? = null, val confirmClear: Boolean = false)

/** The Queue section's state over [queue] (docs/ui.md); the open Clear dialog lives in [handle], so it survives process death. */
internal class QueueViewModel(private val queue: QueueRepository, private val handle: SavedStateHandle) : ViewModel() {
    private val confirmClear = handle.getMutableStateFlow(CONFIRM_CLEAR, false)

    val uiState: StateFlow<QueueUiState> = combine(queue.queue(), confirmClear) { list, confirm -> QueueUiState(list, confirm) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), QueueUiState(confirmClear = confirmClear.value))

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

    /** Marks [id] as the entry playing and hands back what to play. */
    suspend fun playFromQueue(id: Long): PlayItem? = queue.playFromQueue(id)

    private companion object {
        const val CONFIRM_CLEAR = "confirmClear"

        // why: the queue keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
