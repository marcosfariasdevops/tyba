package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ScopeChoices
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UpdatesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.within
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.ChipInspect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The feed's one-time archive offer (docs/ui.md): shown until it is accepted or declined. */
// why: accepting turns archiving on and retires the offer in one transaction, which only Library runs until the download settings leave it (#716)
internal interface ArchiveOffer {
    fun shown(): Flow<Boolean>

    suspend fun accept()

    suspend fun decline()
}

/** Starts a refresh round and reports what it found as startup notices. */
// why: the notices go to the startup channel Library holds until services and startup leave it (#946)
internal fun interface FeedRefresher {
    fun refresh(mode: RefreshMode)
}

/** Tells the titles reload which channels' items came on screen (docs/library.md). */
// why: the titles reload is still Library's
internal fun interface TitlesOnScreen {
    fun onScreen(keys: List<SubKey>)
}

/**
 * What the Feed draws (docs/ui.md). [items] is null until the first query answers, so the first frame is a skeleton; [subscriptions] likewise;
 * [selection] is the scope's picks, kept within [choices] once those load; [channel] is the strip's channel and [inspecting] the chip whose channels are open.
 */
internal data class FeedUiState(
    val items: List<FeedItem>? = null,
    val end: ListEnd = ListEnd.NONE,
    val more: Boolean = false,
    val limit: Int = 0,
    val subscriptions: List<Subscription>? = null,
    val installed: List<InstalledExtension> = emptyList(),
    val selection: FeedFilter = FeedFilter(),
    val choices: ScopeChoices? = null,
    val hideWatched: Boolean = false,
    val archiveOffer: Boolean = false,
    val running: Boolean = false,
    val imports: Int = 0,
    val channel: String? = null,
    val inspecting: ChipInspect? = null,
) {
    /** The selection within [choices], with its chips and toggles. */
    val scope: LibraryScope get() = selection.within(choices)
}

/**
 * The Feed's state over its repositories (docs/ui.md): the list as a pager the ViewModel owns, the scope bar's picks, the search query, the strip's channel
 * and the open chip's channels. The query, picks, channel, open chip and the pager's limit live in [handle], so they survive process death.
 */
internal class FeedViewModel(
    private val feed: FeedRepository,
    groups: GroupRepository,
    subscriptions: SubscriptionRepository,
    private val prefs: PrefStore,
    private val archive: ArchiveOffer,
    private val refresher: FeedRefresher,
    private val titles: TitlesOnScreen,
    private val handle: SavedStateHandle,
) : ViewModel() {
    /** The search query. */
    // why: a text field must read its text synchronously, so the field reads Compose state; a StateFlow collected in the UI would lag a keystroke and move the cursor
    var query: String by mutableStateOf(handle.get<String>(QUERY).orEmpty())
        private set

    private val selection = MutableStateFlow(readSelection())
    private val channel = MutableStateFlow(handle.get<String>(CHANNEL))
    private val inspecting = MutableStateFlow(handle.get<String>(INSPECT))
    private val offered = MutableStateFlow<ScopeChoices?>(null)

    // why: the pager lives as long as this ViewModel, so a return to the Feed shows its last page in the first frame (#433); after process death the saved limit makes the new one
    private val pager = handle.get<Int>(LIMIT)?.let { feed.pager(viewModelScope, it) } ?: feed.pager(viewModelScope)

    init {
        pager.setFilter(selection.value, query.trim())
    }

    /** The list's paging, for the grid's tail. */
    val list: PagedList get() = pager

    /** The refresh round's progress, apart from [uiState] so a tick does not draw the whole screen again. */
    val updates: StateFlow<UpdatesState> get() = feed.updates

    private val hidden = prefs.prefState(HideWatchedPref)

    private val listPart = combine(pager.items, pager.end, pager.more) { items, end, more ->
        // why: saved with each page so a restored process asks for as many items as were shown
        handle[LIMIT] = pager.limit
        ListPart(items, end, more, pager.limit)
    }

    private val sourcePart = combine(groups.grouped(), groups.scopeChoices().onEach(::offer), selection) { grouped, choices, picked ->
        SourcePart(grouped.subscriptions, grouped.extensions, choices, picked)
    }

    private val flagsPart = combine(hidden, archive.shown(), feed.updates.map { it.running }.distinctUntilChanged(), subscriptions.imports) { hide, offer, running, imports ->
        FlagsPart(hide, offer, running, imports)
    }

    private val viewPart = combine(channel, inspecting) { c, i -> c to i }

    val uiState: StateFlow<FeedUiState> = combine(listPart, sourcePart, flagsPart, viewPart) { l, s, f, v ->
        FeedUiState(
            l.items, l.end, l.more, l.limit, s.subscriptions, s.installed, s.selection, s.choices, f.hideWatched, f.archiveOffer, f.running, f.imports, v.first,
            inspectOf(v.second, s.choices),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), FeedUiState(selection = selection.value, hideWatched = hidden.value))

    /** Reads the Feed again while it is on screen; [pause] stops its query when it is not. */
    fun resume() = pager.resume()

    fun pause() = pager.pause()

    fun search(text: String) {
        val before = query.trim()
        query = text
        handle[QUERY] = text
        if (text.trim() == before) return
        pager.setFilter(selection.value, text.trim())
        pick(null)
    }

    /** Takes [next] as the scope's picks, dropping what the choices no longer offer. */
    fun select(next: FeedFilter) = apply(next.within(offered.value).selection)

    /** Shows only [key]'s channel ("source/creatorId"), or every channel again for null. */
    fun pick(key: String?) {
        channel.value = key
        handle[CHANNEL] = key
    }

    /** Opens the channels of the chip [target], or closes the list for null. */
    fun inspect(target: ChipInspect?) {
        val key = when (target) {
            is ChipInspect.UserGroup -> GROUP_KEY + target.group.id
            is ChipInspect.AutoCategory -> CATEGORY_KEY + target.category
            null -> null
        }
        inspecting.value = key
        handle[INSPECT] = key
    }

    fun hideWatched(on: Boolean) {
        viewModelScope.launch { prefs.set(HideWatchedPref, on) }
    }

    /** One refresh round, unless one runs. */
    fun refresh(mode: RefreshMode = RefreshMode.SMART) {
        if (feed.updates.value.running) return
        refresher.refresh(mode)
    }

    fun stopRefresh() = feed.stopRefresh()

    fun acceptArchiveOffer() {
        viewModelScope.launch { archive.accept() }
    }

    fun declineArchiveOffer() {
        viewModelScope.launch { archive.decline() }
    }

    /** The channels whose items are on screen now. */
    fun onScreen(keys: List<SubKey>) = titles.onScreen(keys)

    // why: the choices come with the query, in this ViewModel's pipeline, so picks they no longer offer drop out for good and do not come back with the choice
    private fun offer(choices: ScopeChoices) {
        offered.value = choices
        apply(selection.value.within(choices).selection)
    }

    private fun apply(next: FeedFilter) {
        if (next == selection.value) return
        selection.value = next
        write(next)
        pager.setFilter(next, query.trim())
        pick(null)
    }

    private fun inspectOf(key: String?, choices: ScopeChoices?): ChipInspect? = when {
        key == null || choices == null -> null
        key.startsWith(GROUP_KEY) -> choices.groups.firstOrNull { it.id == key.removePrefix(GROUP_KEY).toLongOrNull() }?.let { ChipInspect.UserGroup(it) }
        key.startsWith(CATEGORY_KEY) -> ChipInspect.AutoCategory(key.removePrefix(CATEGORY_KEY))
        else -> null
    }

    // why: a saved state holds strings and lists of them, not the sets and enums of a FeedFilter; an ArrayList is the list type it takes on every platform
    private fun write(f: FeedFilter) {
        handle[GROUP] = f.groupId?.toString().orEmpty()
        handle[TYPES] = ArrayList(f.types.map { it.name })
        handle[SOURCES] = ArrayList(f.sources)
        handle[CATEGORIES] = ArrayList(f.categories)
        handle[FREQUENCIES] = ArrayList(f.frequencies.map { it.name })
    }

    // why: a saved name an update of the app has since dropped reads as no pick, not a crash on restore
    private fun readSelection() = FeedFilter(
        handle.get<String>(GROUP)?.toLongOrNull(),
        handle.get<List<String>>(TYPES).orEmpty().mapNotNull { n -> ContentType.entries.firstOrNull { it.name == n } }.toSet(),
        handle.get<List<String>>(SOURCES).orEmpty().toSet(),
        handle.get<List<String>>(CATEGORIES).orEmpty().toSet(),
        handle.get<List<String>>(FREQUENCIES).orEmpty().mapNotNull { n -> UploadFrequency.entries.firstOrNull { it.name == n } }.toSet(),
    )

    private class ListPart(val items: List<FeedItem>?, val end: ListEnd, val more: Boolean, val limit: Int)

    private class SourcePart(val subscriptions: List<Subscription>, val installed: List<InstalledExtension>, val choices: ScopeChoices, val selection: FeedFilter)

    private class FlagsPart(val hideWatched: Boolean, val archiveOffer: Boolean, val running: Boolean, val imports: Int)

    private companion object {
        const val QUERY = "query"
        const val GROUP = "group"
        const val TYPES = "types"
        const val SOURCES = "sources"
        const val CATEGORIES = "categories"
        const val FREQUENCIES = "frequencies"
        const val CHANNEL = "channel"
        const val INSPECT = "inspect"
        const val LIMIT = "limit"
        const val GROUP_KEY = "g:"
        const val CATEGORY_KEY = "c:"

        // why: the list keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
