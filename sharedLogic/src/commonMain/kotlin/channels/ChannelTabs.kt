package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Cached
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagePuller
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One tab's paging state; [page] is null until the cached page or the first fetch arrives. */
public data class TabState(
    val page: TabPage? = null,
    val cursor: String? = null,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    /** Items and posts fetched so far, before Distractions hide any; the Load more footer counts these. */
    val loaded: Int = 0,
    /** Whether [error] is of a further page, which leaves the ones before it whole; false for a first page's. */
    val moreFailed: Boolean = false,
)

private val TabPage.isEmpty: Boolean get() = items.isEmpty() && playlists.isEmpty() && posts.isEmpty()

/** What a channel tab shows: skeletons until a page arrives, an empty state, or its playlists, posts or items. */
public enum class TabView { LOADING, EMPTY, PLAYLISTS, POSTS, ITEMS }

/** Which [TabView] [tab] shows; Playlists and Community list their own kind, every other tab counts items and posts fetched. */
public fun TabState.view(tab: CreatorTab): TabView {
    val page = page ?: return TabView.LOADING
    return when (tab) {
        CreatorTab.PLAYLISTS -> if (page.playlists.isEmpty()) TabView.EMPTY else TabView.PLAYLISTS
        CreatorTab.COMMUNITY -> if (page.posts.isEmpty()) TabView.EMPTY else TabView.POSTS
        else -> if (loaded == 0) TabView.EMPTY else TabView.ITEMS
    }
}

/** Where a channel page's uploads come from: unknown until its info arrives, the stored feed, or the source's tabs. */
public enum class ChannelUploads { UNKNOWN, LOCAL, REMOTE }

/** A source that lists the channel's uploads gives tabs; otherwise the page shows what the feed stored. */
public val ChannelInfo?.uploads: ChannelUploads get() = when {
    this == null -> ChannelUploads.UNKNOWN
    hasUploads -> ChannelUploads.REMOTE
    else -> ChannelUploads.LOCAL
}

/** The tabs of one channel page, already filtered by Distractions: hidden tabs are not listed and hidden items are not in a page. Not thread-safe: call from one dispatcher (the UI's). */
public class ChannelTabs(
    private val scope: CoroutineScope,
    private val cached: suspend (CreatorTab) -> Cached<TabPage>?,
    private val fetch: suspend (tab: CreatorTab, cursor: String?) -> TabPage,
    distractions: Flow<Distractions> = flowOf(Distractions()),
    autoload: Flow<Boolean> = flowOf(true),
    busy: () -> Boolean = { false },
) : PagedList {
    private val tabsFlow = MutableStateFlow<List<CreatorTab>>(emptyList())
    private val selectedFlow = MutableStateFlow<CreatorTab?>(null)
    private val loadedStates = CreatorTab.entries.associateWith { MutableStateFlow(TabState()) }
    private val states = CreatorTab.entries.associateWith { MutableStateFlow(TabState()) }
    private val started = mutableSetOf<CreatorTab>()
    private var hidden = Distractions()
    private var available: List<CreatorTab> = emptyList()

    private val puller = PagePuller(scope, autoload, busy, pull = ::fetchMore)

    init {
        scope.launch {
            distractions.collect {
                hidden = it
                CreatorTab.entries.forEach(::publish)
                showVisibleTabs(preferred = null, reselect = false)
            }
        }
    }

    /** The selected tab's foot; follows the selection. */
    override val end: StateFlow<ListEnd> get() = puller.end
    override val loaded: StateFlow<Int> get() = puller.loaded
    override val more: StateFlow<Boolean> get() = puller.more
    override fun nearEnd(): Unit = puller.nearEnd()

    private fun syncPuller() {
        val st = selectedFlow.value?.let { states.getValue(it).value }
        puller.update(st?.cursor != null, st?.loading == true, st?.loaded ?: 0)
    }

    public val tabs: StateFlow<List<CreatorTab>> = tabsFlow.asStateFlow()
    public val selected: StateFlow<CreatorTab?> = selectedFlow.asStateFlow()

    /** Hot per-tab state; the same flow for the same tab. */
    public fun state(tab: CreatorTab): StateFlow<TabState> = states.getValue(tab).asStateFlow()

    private fun publish(tab: CreatorTab) {
        val raw = loadedStates.getValue(tab).value
        val page = raw.page
        states.getValue(tab).value = raw.copy(page = page?.copy(items = page.items.distinctBy { it.id }.filterNot { hidden.hides(Surface.CHANNEL_PAGE, it.candidate("")) }, playlists = page.playlists.distinctBy { it.id }, posts = page.posts.distinctBy { it.id }.filterNot { hidden.hidesPost(it) }), loaded = page?.let { it.items.size + it.posts.size } ?: 0)
        syncPuller()
    }

    private fun change(tab: CreatorTab, transform: (TabState) -> TabState) {
        loadedStates.getValue(tab).update(transform)
        publish(tab)
    }

    private fun showVisibleTabs(preferred: CreatorTab?, reselect: Boolean) {
        val visible = available.filterNot(hidden::hidesTab)
        tabsFlow.value = visible
        if (!reselect && selectedFlow.value in visible) return
        val tab = visible.firstOrNull { it == preferred } ?: visible.firstOrNull { it == CreatorTab.VIDEOS } ?: visible.firstOrNull()
        selectedFlow.value = tab
        syncPuller()
        tab?.let(::start)
    }

    /** The channel's tabs (hidden ones are dropped), once its info arrives. Selects [preferred] when listed, else VIDEOS, else the first; starts that tab. */
    public fun setTabs(available: List<CreatorTab>, preferred: CreatorTab? = null) {
        if (available == this.available) return
        this.available = available
        showVisibleTabs(preferred, reselect = true)
    }

    /** Ignored for a tab not in [tabs]. Starts the tab the first time. */
    public fun select(tab: CreatorTab) {
        if (tab !in tabsFlow.value) return
        selectedFlow.value = tab
        syncPuller()
        start(tab)
    }

    /** Fetches the selected tab's first page again; what is shown stays until it lands. A fetch already running makes it a no-op. */
    public fun refresh() {
        selectedFlow.value?.let { load(it, more = false) }
    }

    /** Next page of the selected tab, merged distinctBy id, now even when paused. */
    override fun loadMore(): Unit = puller.loadMore()

    private fun fetchMore() {
        val tab = selectedFlow.value ?: return
        if (loadedStates.getValue(tab).value.cursor == null) return
        load(tab, more = true)
    }

    // why: the cached first page is drawn at once, then replaced in place by the fetch; a fresh one is kept, with its cursor, and the source is not asked
    private fun start(tab: CreatorTab) {
        if (!started.add(tab)) return
        scope.launch {
            val c = cached(tab)
            if (c != null && c.fresh) {
                change(tab) { it.copy(page = c.value, cursor = c.value.nextCursor) }
                return@launch
            }
            change(tab) { it.copy(page = c?.value) }
            load(tab, more = false)
        }
    }

    private fun load(tab: CreatorTab, more: Boolean) {
        val st = loadedStates.getValue(tab)
        if (st.value.loading) return
        change(tab) {
            // why: the empty page of a first page that failed says nothing of the tab, which is loading as it was before
            val page = it.page.takeUnless { p -> !more && it.error != null && p?.isEmpty == true }
            it.copy(page = page, loading = true, loadingMore = more, error = null, moreFailed = false)
        }
        scope.launch {
            try {
                runCatchingExceptions {
                    val next = fetch(tab, if (more) st.value.cursor else null)
                    val old = st.value.page
                    val page = if (more && old != null) {
                        TabPage(
                            (old.items + next.items).distinctBy { it.id },
                            (old.playlists + next.playlists).distinctBy { it.id },
                            (old.posts + next.posts).distinctBy { it.id },
                            next.nextCursor,
                        )
                    } else {
                        next
                    }
                    change(tab) { it.copy(page = page, cursor = next.nextCursor) }
                }.onFailure { e ->
                    change(tab) { it.copy(error = e.errorText(), page = it.page ?: TabPage(), moreFailed = more) }
                }
            } finally {
                change(tab) { it.copy(loading = false, loadingMore = false) }
            }
        }
    }
}
