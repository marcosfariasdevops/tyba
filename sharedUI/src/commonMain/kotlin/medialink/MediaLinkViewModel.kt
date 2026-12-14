package io.gitlab.marcosfariasdev.tyba.sharedui.medialink

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MemberContinue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The tab of Recent, the first one; a member's tab is its key. */
internal const val RECENT_TAB = "recent"

/**
 * What a media link's page draws (ADR 0006, docs/ui.md). [loading] until the first answer, then [page] is null once the link is gone; [watchedMillis] is the
 * total watch time; [progress] is the history of each Continue item, by "source/itemId"; [reload] counts refreshes, so a member's own page is fetched again;
 * [error] is the text of the last failed action.
 */
internal data class MediaLinkUiState(
    val loading: Boolean = true,
    val page: MediaLinkPage? = null,
    val watchedMillis: Long = 0,
    val progress: Map<String, HistoryEntry> = emptyMap(),
    val tabKey: String = RECENT_TAB,
    val renaming: Boolean = false,
    val editing: Boolean = false,
    val addingMember: Boolean = false,
    val refreshing: Boolean = false,
    val reload: Int = 0,
    val error: String? = null,
) {
    /** The link has been removed (its last-but-one member was unlinked), so the page has nothing left to show. */
    val gone: Boolean get() = !loading && page == null
}

/**
 * A media link's page state over the repositories (ADR 0006): the page and its watch time, the open tab, the open dialogs and the actions on the link and
 * its members. The link is the route's, read from [handle]; the tab and the open dialogs live in [handle], so they survive process death.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class MediaLinkViewModel(
    private val mediaLinks: MediaLinkRepository,
    history: HistoryRepository,
    private val series: SeriesRepository,
    private val feed: FeedRepository,
    handle: SavedStateHandle,
) : ViewModel() {
    private val id = handle.toRoute<MediaLinkRoute>().id

    private val tab = handle.getMutableStateFlow(TAB, RECENT_TAB)
    private val renaming = handle.getMutableStateFlow(RENAMING, false)
    private val editing = handle.getMutableStateFlow(EDITING, false)
    private val addingMember = handle.getMutableStateFlow(ADDING, false)
    private val refreshing = MutableStateFlow(false)
    private val reload = MutableStateFlow(0)
    private val error = MutableStateFlow<String?>(null)

    // why: one collection of the page, which fetches the unfollowed members, with the history of its Continue items riding on each answer
    private val loaded: Flow<Pair<MediaLinkPage?, Map<String, HistoryEntry>>> = mediaLinks.mediaLinkPage(id).flatMapLatest { p ->
        progressOf(p?.continues.orEmpty()).onStart { emit(emptyMap()) }.map { p to it }
    }

    private val watched: Flow<Long> = history.mediaLinkTotals(id).map { it.watchedMillis }.onStart { emit(0L) }

    private val data = combine(loaded, watched) { (p, pr), w -> Triple(p, w, pr) }

    private val shown = combine(tab, renaming, editing, addingMember) { t, r, e, a -> Shown(t, r, e, a) }

    private val work = combine(refreshing, reload, error) { busy, n, e -> Work(busy, n, e) }

    val uiState: StateFlow<MediaLinkUiState> = combine(data, shown, work) { (p, w, pr), s, k ->
        MediaLinkUiState(false, p, w, pr, s.tab, s.renaming, s.editing, s.addingMember, k.refreshing, k.reload, k.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), MediaLinkUiState())

    private fun progressOf(continues: List<MemberContinue>): Flow<Map<String, HistoryEntry>> = if (continues.isEmpty()) {
        flowOf(emptyMap())
    } else {
        combine(
            continues.map { c ->
                val itemId = c.next.item.itemId
                series.progress(c.key.source, listOf(itemId)).map { rows -> rows[itemId]?.let { (c.key.source + "/" + itemId) to it } }
            },
        ) { rows -> rows.filterNotNull().toMap() }
    }

    fun selectTab(key: String) {
        tab.value = key
    }

    fun showRename(show: Boolean) {
        renaming.value = show
    }

    fun showEditMembers(show: Boolean) {
        error.value = null
        editing.value = show
    }

    fun showAddMember(show: Boolean) {
        addingMember.value = show
    }

    /** Fetches every followed member again, and the open member's own page. */
    fun refresh() {
        reload.value += 1
        if (refreshing.value) return
        val members = uiState.value.page?.link?.followed.orEmpty()
        refreshing.value = true
        viewModelScope.launch {
            try {
                members.forEach { feed.refreshSubscription(it.source, it.creatorId) }
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: a member that fails to refresh shows on its own tab, so the failure is only logged here
                println("(tyba.medialink) refresh failed: ${e.errorText()}")
            } finally {
                refreshing.value = false
            }
        }
    }

    fun rename(name: String) = act { mediaLinks.renameMediaLink(id, name) }

    fun setAvatar(key: MemberKey) = act { mediaLinks.setMediaLinkAvatar(id, key) }

    fun setPreferredSource(source: String?) = act { mediaLinks.setPreferredSource(id, source) }

    /** Stores [order] as the members' order. */
    fun reorder(order: List<MemberKey>) = act { order.forEachIndexed { i, key -> mediaLinks.moveMember(id, key, i) } }

    fun follow(key: MemberKey) = act { mediaLinks.followMember(id, key) }

    fun unfollow(key: MemberKey) = act { mediaLinks.unfollowMember(id, key) }

    /** Takes [key] out of the link, which removes the link once one member is left. */
    fun unlink(key: MemberKey) = act { mediaLinks.removeFromMediaLink(id, key) }

    private fun act(block: suspend () -> Unit) {
        error.value = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                // why: a failed action is shown in Edit members, never fatal; CancellationException is rethrown above
                error.value = e.errorText()
            }
        }
    }

    private data class Shown(val tab: String, val renaming: Boolean, val editing: Boolean, val addingMember: Boolean)

    private data class Work(val refreshing: Boolean, val reload: Int, val error: String?)

    private companion object {
        const val TAB = "tab"
        const val RENAMING = "renaming"
        const val EDITING = "editing"
        const val ADDING = "adding"

        // why: the page keeps running through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
