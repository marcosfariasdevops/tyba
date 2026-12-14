package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.key
import io.gitlab.marcosfariasdev.tyba.sharedui.show
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What a channel page draws outside its tabs (docs/ui.md). [info] is the cached header until the fresh one arrives, null before either; [subscription] is null when not
 * followed; [canHide] and [hidden] pick the Hide or Unhide button; [confirmUnsub], [subscribing] and [linking] are the open dialogs.
 */
internal data class ChannelUiState(
    val info: ChannelInfo? = null,
    val subscription: Subscription? = null,
    val linkedIn: MediaLinkView? = null,
    val canHide: Boolean = false,
    val hidden: Boolean = false,
    val refreshingLocal: Boolean = false,
    val confirmUnsub: Boolean = false,
    val subscribing: Boolean = false,
    val linking: Boolean = false,
)

/**
 * A channel page's header, subscription and dialogs (docs/ui.md), for the channel its navigation route names ([handle] holds the route's arguments, as
 * Navigation fills it). The open dialogs live in [handle], so they survive process death. The uploads tabs are not here: a media link's channel tab shares them.
 */
internal class ChannelViewModel(
    private val subscriptions: SubscriptionRepository,
    private val channels: ChannelRepository,
    mediaLinks: MediaLinkRepository,
    private val feed: FeedRepository,
    private val prefs: PrefStore,
    handle: SavedStateHandle,
) : ViewModel() {
    private val source: String = checkNotNull(handle[SOURCE])
    private val creatorId: String = checkNotNull(handle[CREATOR_ID])
    private val name: String? = handle[NAME]
    private val key = SubKey(source, creatorId)

    private val info = MutableStateFlow<ChannelInfo?>(null)
    private val refreshing = MutableStateFlow(false)
    private val confirmUnsub = handle.getMutableStateFlow(CONFIRM_UNSUB, false)
    private val subscribing = handle.getMutableStateFlow(SUBSCRIBING, false)
    private val linking = handle.getMutableStateFlow(LINKING, false)
    private var loading: Job? = null

    private val hiding = combine(channels.canHide(source, creatorId), prefs.pref(HiddenChannelsPref).map { l -> l.any { it.key == key } }) { can, hidden -> can to hidden }

    private val dialogs = combine(refreshing, confirmUnsub, subscribing, linking) { r, c, s, l -> Dialogs(r, c, s, l) }

    val uiState: StateFlow<ChannelUiState> = combine(info, subscriptions.of(source, creatorId), mediaLinks.mediaLinks().map { it.of(key).firstOrNull() }, hiding, dialogs) { i, sub, link, (can, hidden), d ->
        ChannelUiState(i, sub, link, can, hidden, d.refreshing, d.confirmUnsub, d.subscribing, d.linking)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), ChannelUiState())

    init {
        reload()
    }

    /** Loads the header: the cached one at once, the source's once it answers. Again when the titles language changes (docs/library.md). */
    fun reload() {
        loading?.cancel()
        loading = viewModelScope.launch {
            info.value = channels.cachedInfo(source, creatorId)
            info.value = channels.info(source, creatorId, name)
        }
    }

    /** Refreshes the subscription of a channel that shows the stored feed. */
    fun refreshLocal() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                feed.refreshSubscription(source, creatorId)
            } finally {
                refreshing.value = false
            }
        }
    }

    fun askUnsubscribe(ask: Boolean) {
        confirmUnsub.value = ask
    }

    fun unsubscribe() {
        confirmUnsub.value = false
        viewModelScope.launch { subscriptions.remove(source, creatorId) }
    }

    fun showSubscribe(show: Boolean) {
        subscribing.value = show
    }

    fun showLinking(show: Boolean) {
        linking.value = show
    }

    fun hide(channelName: String) {
        viewModelScope.launch { channels.hide(HiddenChannel(source, creatorId, channelName)) }
    }

    fun unhide() {
        viewModelScope.launch { channels.unhide(key) }
    }

    private class Dialogs(val refreshing: Boolean, val confirmUnsub: Boolean, val subscribing: Boolean, val linking: Boolean)

    private companion object {
        // why: the names of ChannelRoute's properties, which Navigation saves its arguments under
        const val SOURCE = "source"
        const val CREATOR_ID = "creatorId"
        const val NAME = "name"
        const val CONFIRM_UNSUB = "confirmUnsub"
        const val SUBSCRIBING = "subscribing"
        const val LINKING = "linking"

        // why: the page keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
