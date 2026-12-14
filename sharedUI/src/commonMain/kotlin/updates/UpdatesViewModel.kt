package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UpdateRound
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdatesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What Updates draws (docs/ui.md): [rounds] is null until the first query answers, so the first frame is a skeleton and not "no updates"; [running] is a refresh round. */
internal data class UpdatesUiState(val rounds: List<UpdateRound>? = null, val running: Boolean = false) {
    val unread: Int get() = rounds?.sumOf { it.unread } ?: 0
}

/** Library › Updates over [updates] and the refresh round [feed] runs (docs/ui.md). The list's scroll is the grid's own state, so nothing here needs a SavedStateHandle. */
internal class UpdatesViewModel(private val updates: UpdatesRepository, private val feed: FeedRepository) : ViewModel() {
    val uiState: StateFlow<UpdatesUiState> = combine(updates.rounds(), feed.updates.map { it.running }.distinctUntilChanged()) { rounds, running ->
        UpdatesUiState(rounds, running)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), UpdatesUiState())

    fun markRead(source: String, itemId: String) {
        viewModelScope.launch { updates.markRead(source, itemId) }
    }

    fun markAllRead() {
        viewModelScope.launch { updates.markAllRead() }
    }

    /** A smart refresh round, unless one runs. */
    fun refresh() {
        feed.refreshLater()
    }

    private companion object {
        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
