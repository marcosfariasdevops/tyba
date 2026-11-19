package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.errorText
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One tab's paging state; [page] is null until the cached page or the first fetch arrives. */
public data class TabState(
    val page: TabPage? = null,
    val cursor: String? = null,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
)

/** The tabs of one channel page. Not thread-safe: call from one dispatcher (the UI's). */
public class ChannelTabs(
    private val scope: CoroutineScope,
    private val cached: suspend (CreatorTab) -> TabPage?,
    private val fetch: suspend (tab: CreatorTab, cursor: String?) -> TabPage,
) {
    private val tabsFlow = MutableStateFlow<List<CreatorTab>>(emptyList())
    private val selectedFlow = MutableStateFlow<CreatorTab?>(null)
    private val states = CreatorTab.entries.associateWith { MutableStateFlow(TabState()) }
    private val started = mutableSetOf<CreatorTab>()

    public val tabs: StateFlow<List<CreatorTab>> = tabsFlow.asStateFlow()
    public val selected: StateFlow<CreatorTab?> = selectedFlow.asStateFlow()

    /** Hot per-tab state; the same flow for the same tab. */
    public fun state(tab: CreatorTab): StateFlow<TabState> = states.getValue(tab).asStateFlow()

    /** The channel's tabs, once its info arrives. Selects [preferred] when listed, else VIDEOS, else the first; starts that tab. */
    public fun setTabs(available: List<CreatorTab>, preferred: CreatorTab? = null) {
        if (available == tabsFlow.value) return
        tabsFlow.value = available
        val tab = available.firstOrNull { it == preferred } ?: available.firstOrNull { it == CreatorTab.VIDEOS } ?: available.firstOrNull()
        selectedFlow.value = tab
        tab?.let(::start)
    }

    /** Ignored for a tab not in [tabs]. Starts the tab the first time. */
    public fun select(tab: CreatorTab) {
        if (tab !in tabsFlow.value) return
        selectedFlow.value = tab
        start(tab)
    }

    /** Next page of the selected tab, merged distinctBy id. */
    public fun loadMore() {
        val tab = selectedFlow.value ?: return
        if (states.getValue(tab).value.cursor == null) return
        load(tab, more = true)
    }

    // why: the cached first page is drawn at once, then replaced in place by the fetch
    private fun start(tab: CreatorTab) {
        if (!started.add(tab)) return
        scope.launch {
            val page = cached(tab)
            states.getValue(tab).update { it.copy(page = page) }
            load(tab, more = false)
        }
    }

    private fun load(tab: CreatorTab, more: Boolean) {
        val st = states.getValue(tab)
        if (st.value.loading) return
        st.update { it.copy(loading = true, loadingMore = more, error = null) }
        scope.launch {
            try {
                val next = fetch(tab, if (more) st.value.cursor else null)
                val old = st.value.page
                val page = if (more && old != null) TabPage(
                    (old.items + next.items).distinctBy { it.id }, (old.playlists + next.playlists).distinctBy { it.id },
                    (old.posts + next.posts).distinctBy { it.id }, next.nextCursor,
                ) else next
                st.update { it.copy(page = page, cursor = next.nextCursor) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                st.update { it.copy(error = e.errorText(), page = it.page ?: TabPage()) }
            } finally {
                st.update { it.copy(loading = false, loadingMore = false) }
            }
        }
    }
}

public fun Library.channelTabs(scope: CoroutineScope, source: String, creatorId: String): ChannelTabs =
    ChannelTabs(scope, { cachedTab(source, creatorId, it) }, { t, c -> channelTab(source, creatorId, t, c) })
