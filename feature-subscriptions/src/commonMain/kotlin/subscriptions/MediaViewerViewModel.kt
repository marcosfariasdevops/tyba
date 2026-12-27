package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the viewer of a channel's media needs besides the list it goes through. */
class MediaViewerViewModel(itemActions: ItemActions, private val device: DeviceState) : ViewModel() {
    val menu: ItemMenuEvents = itemActions.menuEvents()

    /** On a connection that is paid for by what it carries, nothing is fetched ahead. */
    val metered: StateFlow<Boolean> = device.metered

    /** Does [act] to its end, also when the viewer has gone on or is closed: what it did is told then. */
    fun finish(act: suspend () -> Unit) {
        viewModelScope.launch { act() }
    }

    /** Keeps the screen on while a slideshow goes by itself. */
    fun keepAwake(on: Boolean) {
        device.reading.value = on
    }
}
