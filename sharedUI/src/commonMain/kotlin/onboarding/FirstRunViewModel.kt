package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRunPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Whether the introduction shows (docs/ui.md): while start-up says it is due, or once Settings opened it again; [handle] keeps the latter across process death. */
internal class FirstRunViewModel(
    private val handle: SavedStateHandle,
    private val prefs: PrefStore,
    private val extensions: ExtensionRepository,
) : ViewModel() {
    private val due = prefs.prefState(FirstRunPref)

    /** Whether Settings opened it, so Back from its first step returns there. */
    val reopened: StateFlow<Boolean> = handle.getStateFlow(REOPENED, false)

    // why: eager, so a start in the middle of the introduction draws it on the first frame, as the stored value is there already (prefState)
    val open: StateFlow<Boolean> = combine(due, reopened) { state, again -> state == FirstRun.DUE || again }
        .stateIn(viewModelScope, SharingStarted.Eagerly, due.value == FirstRun.DUE || reopened.value)

    /** The step showing, kept here since the flow leaves the composition while the app is locked or in picture-in-picture. */
    val step: StateFlow<Int> = handle.getStateFlow(STEP, 0)

    /** The person turned to [step]. */
    fun turned(step: Int) {
        handle[STEP] = step
    }

    /** Shows it again, from Settings. */
    fun reopen() {
        handle[REOPENED] = true
    }

    /** Puts it away without going anywhere: Back to the Settings that opened it. */
    fun close() {
        handle[REOPENED] = false
        handle[STEP] = 0
    }

    /** Puts it away for good without going anywhere, as a page the person asked for opened in the meantime. */
    fun putAway() {
        viewModelScope.launch { seen() }
    }

    /** A step brought something in from outside, which the Feed shows. */
    fun imported() {
        handle[IMPORTED] = true
    }

    /** Finishes or skips it: [land] goes to the screen that shows what was set up, and it does not come back by itself. */
    fun leave(land: (Destination) -> Unit) {
        viewModelScope.launch {
            val imported = handle.get<Boolean>(IMPORTED) == true
            land(if (!imported && extensions.installed().first().isNotEmpty()) Destination.Browse else Destination.Feed)
            seen()
        }
    }

    private suspend fun seen() {
        handle[IMPORTED] = false
        prefs.set(FirstRunPref, FirstRun.SEEN)
        close()
    }

    private companion object {
        const val REOPENED = "reopened"
        const val IMPORTED = "imported"
        const val STEP = "step"
    }
}
