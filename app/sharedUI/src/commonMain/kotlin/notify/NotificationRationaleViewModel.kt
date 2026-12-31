package io.gitlab.marcosfariasdev.tyba.sharedui.notify

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotificationAskedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotificationNeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.notificationNeeds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The reason to ask for notifications that waits to be given, one at a time and each once per device (docs/ui.md). */
internal class NotificationRationaleViewModel(
    private val prefs: PrefStore,
    subscriptions: SubscriptionRepository,
    downloads: DownloadManager,
) : ViewModel() {
    private val waiting = MutableStateFlow<NotificationNeed?>(null)
    val need: StateFlow<NotificationNeed?> = waiting.asStateFlow()

    init {
        viewModelScope.launch {
            notificationNeeds(prefs.pref(NewUploadsPref), subscriptions.all(), downloads.busy, prefs.pref(SyncReachablePref)).collect { found ->
                // why: the first one waits; a later one asks the next time it happens
                if (found !in prefs.prefValue(NotificationAskedPref)) waiting.update { it ?: found }
            }
        }
    }

    /**
     * The reason [given] got its answer: it is not given again, [request] asks the system (true once granted) and a refusal is said with
     * [refused]. The sheet leaves at once, so this goes on without it, and a second press does nothing.
     */
    fun answer(given: NotificationNeed, request: suspend () -> Boolean, refused: suspend () -> Unit) {
        if (waiting.value != given) return
        answered(given)
        viewModelScope.launch { if (!request()) refused() }
    }

    private fun answered(given: NotificationNeed) {
        waiting.value = null
        viewModelScope.launch { prefs.set(NotificationAskedPref, prefs.prefValue(NotificationAskedPref) + given) }
    }

    /** The permission is there, so nothing is to ask. */
    fun unneeded() {
        waiting.value = null
    }
}
