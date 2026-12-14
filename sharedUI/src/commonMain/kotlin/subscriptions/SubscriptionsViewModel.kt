package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.feedFilterOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.saved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.within
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.show
import io.gitlab.marcosfariasdev.tyba.sharedui.text
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * What Subscriptions draws (docs/ui.md). [subscriptions] and [links] are null until loaded, so the first frame is not "no subscriptions"; [scope] is the picked
 * group and categories within what [choices] offer; [groupsFor] (with [groupsLink] for a media link row), [linkFor], [suggesting] and [unsubFor] are the open dialogs.
 */
internal data class SubscriptionsUiState(
    val subscriptions: List<Subscription>? = null,
    val links: MediaLinks? = null,
    val suggestions: List<LinkSuggestion> = emptyList(),
    val grouped: GroupedSubscriptions? = null,
    val memberships: Map<SubKey, List<Group>> = emptyMap(),
    val categoriesOf: Map<SubKey, Set<String>> = emptyMap(),
    val choices: ScopeChoices? = null,
    val scope: LibraryScope = FeedFilter().within(null),
    val linksOnly: Boolean = false,
    val groupsFor: List<SubKey>? = null,
    val groupsLink: Long? = null,
    val linkFor: SubKey? = null,
    val suggesting: Boolean = false,
    val unsubFor: Subscription? = null,
)

/**
 * The Subscriptions list's state over the repositories (docs/ui.md): the channels and media links the scope and the media link chip narrow, and the dialogs on them.
 * The scope, the chip and the open dialogs live in [handle], so they survive process death.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class SubscriptionsViewModel(
    private val subscriptions: SubscriptionRepository,
    private val groups: GroupRepository,
    mediaLinks: MediaLinkRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    private val selection = handle.getMutableStateFlow(SCOPE, FeedFilter().toSaved())
    private val linksOnly = handle.getMutableStateFlow(LINKS_ONLY, false)
    private val groupsFor = handle.getMutableStateFlow<ArrayList<String>?>(GROUPS_FOR, null)
    private val groupsLink = handle.getMutableStateFlow<Long?>(GROUPS_LINK, null)
    private val linkFor = handle.getMutableStateFlow<String?>(LINK_FOR, null)
    private val suggesting = handle.getMutableStateFlow(SUGGESTING, false)
    private val unsubFor = handle.getMutableStateFlow<String?>(UNSUB_FOR, null)

    // why: what the scope bar offers now, for [selectScope] to drop the picks it no longer offers
    private var offered: ScopeChoices? = null

    private val choices = groups.scopeChoices()

    private val categoriesOf = choices.map { it.categoryMode }.distinctUntilChanged().flatMapLatest { mode: CategoryMode -> groups.subscriptionCategories(mode) }

    // why: the chip is screen-local; with no media link left it must not keep hiding everything
    private val data = combine(subscriptions.all(), mediaLinks.mediaLinks(), mediaLinks.linkSuggestions(), groups.grouped(), groups.bySubscription()) { subs, links, suggestions, grouped, memberships ->
        Data(subs, links, suggestions, grouped, memberships)
    }.onEach { if (it.links.links.isEmpty() && linksOnly.value) linksOnly.value = false }

    // why: picks the choices no longer offer drop out of the stored selection for good, so they do not come back with the choice
    private val picks = combine(choices, selection) { c, s -> c to feedFilterOf(s) }.onEach { (c, f) ->
        offered = c
        val kept = f.within(c).selection
        if (kept != f) selection.value = kept.toSaved()
    }

    private val dialogs = combine(linksOnly, groupsFor, groupsLink, linkFor, suggesting) { only, keys, link, pick, suggest ->
        Dialogs(only, keys?.map(::decode), link, pick?.let(::decode), suggest)
    }

    val uiState: StateFlow<SubscriptionsUiState> = combine(data, categoriesOf, picks, dialogs, unsubFor) { d, cats, (c, f), dlg, unsub ->
        SubscriptionsUiState(
            d.subscriptions, d.links, d.suggestions, d.grouped, d.memberships, cats, c, f.within(c), dlg.linksOnly && d.links.links.isNotEmpty(),
            dlg.groupsFor, dlg.groupsLink, dlg.linkFor, dlg.suggesting, unsub?.let { u -> d.subscriptions.firstOrNull { it.key == decode(u) } },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SubscriptionsUiState())

    fun setLinksOnly(on: Boolean) {
        linksOnly.value = on
    }

    /** Replaces the picked group and categories; picks the choices do not offer drop out. */
    fun selectScope(filter: FeedFilter) {
        selection.value = filter.within(offered).selection.toSaved()
    }

    /** Opens the Groups dialog for [keys], or for media link [link] (ADR 0006: the link itself is ticked in the groups, not its members). */
    fun openGroups(keys: List<SubKey>, link: Long?) {
        groupsLink.value = link
        groupsFor.value = ArrayList(keys.map(::encode))
    }

    fun closeGroups() {
        groupsFor.value = null
        groupsLink.value = null
    }

    fun saveGroups(keys: List<SubKey>, ticked: Set<Long>, link: Long?) {
        closeGroups()
        viewModelScope.launch { groups.setGroupsOfAll(keys, ticked, listOfNotNull(link)) }
    }

    /** Opens the add-to-media-link picker for [key]; null closes it. */
    fun pickLink(key: SubKey?) {
        linkFor.value = key?.let(::encode)
    }

    fun showSuggestions(show: Boolean) {
        suggesting.value = show
    }

    /** Asks to unsubscribe from [sub]; null closes the question. */
    fun askUnsubscribe(sub: Subscription?) {
        unsubFor.value = sub?.let { encode(it.key) }
    }

    fun unsubscribe(sub: Subscription) {
        askUnsubscribe(null)
        viewModelScope.launch { subscriptions.remove(sub.source, sub.creatorId) }
    }

    fun toggleAlwaysArchive(sub: Subscription) {
        viewModelScope.launch { subscriptions.setAlwaysArchive(sub.key, sub.alwaysArchiveSinceMillis == null) }
    }

    private class Data(val subscriptions: List<Subscription>, val links: MediaLinks, val suggestions: List<LinkSuggestion>, val grouped: GroupedSubscriptions, val memberships: Map<SubKey, List<Group>>)

    private class Dialogs(val linksOnly: Boolean, val groupsFor: List<SubKey>?, val groupsLink: Long?, val linkFor: SubKey?, val suggesting: Boolean)

    private companion object {
        const val SCOPE = "scope"
        const val LINKS_ONLY = "linksOnly"
        const val GROUPS_FOR = "groupsFor"
        const val GROUPS_LINK = "groupsLink"
        const val LINK_FOR = "linkFor"
        const val SUGGESTING = "suggesting"
        const val UNSUB_FOR = "unsubFor"
        const val SEP = '\n'

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L

        // why: a saved state holds strings and lists of them, not a SubKey, and an ArrayList is the list type it takes on every platform
        fun FeedFilter.toSaved(): ArrayList<Any?> = ArrayList(saved().map { if (it is List<*>) ArrayList(it) else it })

        fun encode(key: SubKey): String = key.source + SEP + key.creatorId

        fun decode(text: String): SubKey = SubKey(text.substringBefore(SEP), text.substringAfter(SEP))
    }
}
