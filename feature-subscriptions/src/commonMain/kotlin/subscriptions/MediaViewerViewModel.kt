package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.flow.StateFlow

/** What the viewer of a channel's media needs besides the list it goes through. */
class MediaViewerViewModel(itemActions: ItemActions, private val device: DeviceState) : ViewModel() {
    val menu: ItemMenuEvents = itemActions.menuEvents()

    /** On a connection that is paid for by what it carries, nothing is fetched ahead. */
    val metered: StateFlow<Boolean> = device.metered

    /** Keeps the screen on while a slideshow goes by itself. */
    fun keepAwake(on: Boolean) {
        device.reading.value = on
    }
}
