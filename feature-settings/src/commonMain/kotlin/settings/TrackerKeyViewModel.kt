package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerSignIns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerClientIdPref
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Client ID page shows. */
@Immutable
data class TrackerKeyUiState(
    /** The Client ID this device holds. */
    val stored: String? = null,
    /** The text was sent once and cannot be a Client ID. */
    val wrong: Boolean = false,
    /** The sign-in waits for the browser. */
    val waiting: Boolean = false,
    val failed: Boolean = false,
    /** Signed in, or the ID was removed: the page has nothing left to do. */
    val done: Boolean = false,
)

/** The page of the person's own Client ID of [service]: saves it in [prefs] and signs in with it through [signIns]. */
class TrackerKeyViewModel(private val service: TrackerService, private val prefs: PrefStore, private val signIns: TrackerSignIns) : ViewModel() {
    private data class Form(val wrong: Boolean = false, val done: Boolean = false)

    private val form = MutableStateFlow(Form())

    /** What the person typed, or null while they typed nothing over the stored ID. */
    // why: Compose state, since a text field that reads its own text back from a flow can lose what is typed meanwhile
    var typed: String? by mutableStateOf(null)
        private set

    val uiState: StateFlow<TrackerKeyUiState> = combine(form, prefs.pref(trackerClientIdPref(service)), signIns.current) { form, stored, signIn ->
        val own = signIn?.takeIf { it.service == service }
        TrackerKeyUiState(stored, form.wrong, waiting = own?.failed == false, failed = own?.failed == true, done = form.done)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TrackerKeyUiState())

    fun edit(text: String) {
        if (uiState.value.failed) signIns.forget()
        typed = text
        form.value = Form()
    }

    /** Saves the typed ID and signs in with it; [open] shows a page in the browser and tells whether it did. */
    fun save(open: (String) -> Boolean) {
        val id = (typed ?: uiState.value.stored.orEmpty()).trim()
        if (!service.isClientId(id)) {
            form.value = Form(wrong = true)
            return
        }
        viewModelScope.launch {
            prefs.set(trackerClientIdPref(service), id)
            if (signIns.start(service, id, open).await()) form.value = Form(done = true)
        }
    }

    fun cancel() = signIns.forget()

    /** Removes the ID and the account signed in with it. */
    fun remove() {
        if (signIns.current.value?.service == service) signIns.forget()
        viewModelScope.launch {
            prefs.set(trackerAccountPref(service), null)
            prefs.set(trackerClientIdPref(service), null)
            form.value = Form(done = true)
        }
    }
}
