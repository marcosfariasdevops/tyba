package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What the channel list opens on: the [Targets] an item's menu already worked out, or an [Item]'s native creators plus the channels of its linked copies;
 * public, so the platform modules' Koin checks can name it as the parameter the destination passes.
 */
sealed interface ChannelListOpening {
    data class Targets(val targets: List<ChannelTarget>) : ChannelListOpening

    /** The item [itemId] on [source] (null for one with no id, such as a post without a video), credited to [creators]. */
    data class Item(val source: String, val itemId: String?, val creators: List<CreatorRef>) : ChannelListOpening
}

/** A channel by its source and id, as the channel list tells the subscribed ones. */
internal data class ChannelKey(val source: String, val creatorId: String)

/**
 * What the channel list draws: the channels it lists ([targets], null while an item's linked copies load), the [subscribed] ones, the [installed]
 * extensions that name their sources, and the channel the Subscribe dialog is open for with the [groups] it offers (null while they load).
 */
@Immutable
internal data class ChannelListUiState(
    val targets: List<ChannelTarget>? = null,
    val subscribed: Set<ChannelKey> = emptySet(),
    val installed: List<InstalledExtension> = emptyList(),
    val subscribing: ChannelTarget? = null,
    val groups: GroupedSubscriptions? = null,
)

/** What the channel list does: open the Subscribe dialog for a channel or close it with null, [subscribe] in the ticked and new groups, and [unsubscribe]. */
@Stable
internal class ChannelListEvents(
    val showSubscribe: (ChannelTarget?) -> Unit,
    val subscribe: suspend (target: ChannelTarget, groupIds: Set<Long>, newGroups: List<String>) -> Unit,
    val unsubscribe: (ChannelTarget) -> Unit,
)

/**
 * The list of every channel an item credits (docs/library.md), opened on [opening]: its targets with whether each is subscribed, over
 * [subscriptions], [groups] for the Subscribe dialog, [extensions] for the source names and [mediaLinks] for the channels of the item's linked copies.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ChannelListViewModel(
    opening: ChannelListOpening,
    private val subscriptions: SubscriptionRepository,
    groups: GroupRepository,
    extensions: ExtensionRepository,
    mediaLinks: MediaLinkRepository,
) : ViewModel() {
    private val subscribing = MutableStateFlow<ChannelTarget?>(null)

    private val targets: Flow<List<ChannelTarget>?> = when (opening) {
        is ChannelListOpening.Targets -> flowOf(opening.targets)

        // why: the copies are read once, as the list was: a link made while it is open shows the next time
        is ChannelListOpening.Item -> flow {
            val copies = opening.itemId?.let { mediaLinks.channelCopies(opening.source, it) }.orEmpty()
            emit(channelTargets(opening.source, opening.creators, copies))
        }
    }

    // why: the groups load only while the Subscribe dialog is up
    private val dialog: Flow<Pair<ChannelTarget?, GroupedSubscriptions?>> = subscribing.flatMapLatest { t ->
        if (t == null) flowOf(null to null) else groups.grouped().map<GroupedSubscriptions, Pair<ChannelTarget?, GroupedSubscriptions?>> { t to it }.onStart { emit(t to null) }
    }

    val uiState: StateFlow<ChannelListUiState> = combine(
        targets.onStart { emit(null) },
        subscriptions.all().map<List<Subscription>, Set<ChannelKey>> { subs -> subs.mapTo(HashSet()) { ChannelKey(it.source, it.creatorId) } }.onStart { emit(emptySet()) },
        extensions.installed().onStart { emit(emptyList()) },
        dialog,
    ) { t, subscribed, installed, d -> ChannelListUiState(t, subscribed, installed, d.first, d.second) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), ChannelListUiState(targets = (opening as? ChannelListOpening.Targets)?.targets))

    val events: ChannelListEvents = ChannelListEvents(::showSubscribe, ::subscribe, ::unsubscribe)

    private fun showSubscribe(target: ChannelTarget?) {
        subscribing.value = target
    }

    private suspend fun subscribe(target: ChannelTarget, groupIds: Set<Long>, newGroups: List<String>) {
        subscriptions.subscribe(target.source, target.creator, groupIds, newGroups)
    }

    private fun unsubscribe(target: ChannelTarget) {
        viewModelScope.launch { subscriptions.remove(target.source, target.creator.id) }
    }

    private companion object {
        // why: the list keeps reading through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
