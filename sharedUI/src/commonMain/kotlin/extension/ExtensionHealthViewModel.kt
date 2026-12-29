package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.ExtensionHealth
import io.gitlab.marcosfariasdev.tyba.sharedlogic.health.ExtensionHealthRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.ChannelUpdate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** Settings › Sources & extensions › Extension health (docs/ui.md). The source open on it lives in [handle], so it survives process death. */
internal class ExtensionHealthViewModel(
    private val repository: ExtensionHealthRepository,
    private val feed: FeedRepository,
    private val handle: SavedStateHandle,
    private val clock: () -> Long,
) : ViewModel() {
    /** Null until the first answer. */
    val health: StateFlow<List<ExtensionHealth>?> = repository.health().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    /** The source whose health is open; empty for the list. */
    val open: StateFlow<String> = handle.getStateFlow(OPEN, "")

    fun open(source: String?) {
        handle[OPEN] = source.orEmpty()
    }

    fun now(): Long = clock()

    fun refresh() {
        feed.refreshLater()
    }

    fun verified(source: String) = repository.verified(source)

    suspend fun channels(source: String): List<ChannelUpdate> = feed.channelUpdates(source)

    private companion object {
        const val OPEN = "health-open"
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
