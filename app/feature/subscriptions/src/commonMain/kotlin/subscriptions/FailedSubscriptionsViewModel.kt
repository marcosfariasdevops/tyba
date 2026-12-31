package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What Failed subscriptions draws: [failed] is null until loaded; [retrying] holds the keys being retried; [unsubFor] is the open question; [sources] names each source. */
@Immutable
data class FailedSubscriptionsUiState(
    val failed: List<Subscription>? = null,
    val retrying: Set<String> = emptySet(),
    val unsubFor: Subscription? = null,
    val sources: InstalledSources = InstalledSources(),
)

/** The subscriptions whose last refresh failed (docs/library.md), each retried or unsubscribed from. The open question is in [handle]. */
class FailedSubscriptionsViewModel(
    private val subscriptions: SubscriptionRepository,
    private val feed: FeedRepository,
    installedSources: InstalledSourcesUseCase,
    handle: SavedStateHandle,
) : ViewModel() {
    private val retrying = MutableStateFlow(emptySet<String>())
    private val unsubFor = handle.getMutableStateFlow<String?>(UNSUB_FOR, null)

    val uiState: StateFlow<FailedSubscriptionsUiState> = combine(subscriptions.failed(), retrying, unsubFor, installedSources.sources()) { list, busy, unsub, sources ->
        FailedSubscriptionsUiState(list, busy, unsub?.let { u -> list.firstOrNull { it.key.toString() == u } }, sources)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), FailedSubscriptionsUiState())

    /** Refreshes [sub] again; [onResult] gets the error message, or null on success. */
    fun retry(sub: Subscription, onResult: (String?) -> Unit) {
        val id = sub.key.toString()
        retrying.update { it + id }
        viewModelScope.launch {
            try {
                onResult(feed.refreshSubscription(sub.source, sub.creatorId))
            } finally {
                retrying.update { it - id }
            }
        }
    }

    /** Asks to unsubscribe from [sub], the failing source alone; null closes the question. */
    fun askUnsubscribe(sub: Subscription?) {
        unsubFor.value = sub?.key?.toString()
    }

    fun unsubscribe(sub: Subscription) {
        askUnsubscribe(null)
        viewModelScope.launch { subscriptions.removeSource(sub.source, sub.creatorId) }
    }

    private companion object {
        const val UNSUB_FOR = "unsubFor"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
