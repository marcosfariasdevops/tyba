package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JointMediaRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkTrustUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import kotlinx.coroutines.launch

/** The media of all the channels chosen in the source that [route] names, which its destination passes as a Koin parameter ([jointMediaParameters]). */
class JointMediaViewModel(channels: ChannelRepository, private val prefs: PrefStore, itemActions: ItemActions, linkTrust: LinkTrustUseCase, route: JointMediaRoute) : ViewModel() {
    val media: ChannelMedia = channels.mediaOfAll(viewModelScope, route.source, route.filter)

    /** What the item menu does on what the posts have. */
    val menu: ItemMenuEvents = itemActions.menuEvents()

    /** What a tappable link in a post does. */
    val links: LinkEvents = linkTrust.events()

    init {
        media.start()
    }

    /** The empty state's way out when SFW mode hid everything. */
    fun turnSfwOff() {
        viewModelScope.launch { prefs.set(SfwModePref, false) }
    }
}
