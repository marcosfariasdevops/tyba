package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagePuller
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public data class CommentThread(
    val comment: Comment,
    val replies: List<Comment> = emptyList(),
    /** Null before the first replies page and after the last. */
    val repliesNext: String? = null,
    val expanded: Boolean = false,
    val loadingReplies: Boolean = false,
    val repliesFailed: Boolean = false,
)

public data class CommentsState(
    val threads: List<CommentThread> = emptyList(),
    val loading: Boolean = false,
    /** The last page failed; [CommentThreads.more] retries it. */
    val failed: Boolean = false,
    /** Every page is loaded. */
    val end: Boolean = false,
)

/**
 * Comments of one item as a [PagedList]: with autoload off every page, the first one too, waits for [loadMore] (the "Load comments" button);
 * a busy source does not stop the first page.
 * [more] appends the next page, [toggleReplies] expands a thread (loading its first page of replies once)
 * or collapses it, [moreReplies] appends a thread's next replies page.
 * Thread-confined: call from one coroutine (the UI's). [fetch] errors never escape; they set the failed flags.
 */
public class CommentThreads(
    private val scope: CoroutineScope,
    autoload: Flow<Boolean> = flowOf(true),
    busy: () -> Boolean = { false },
    private val fetch: suspend (cursor: String?) -> Page<Comment>,
) : PagedList {
    private val _state = MutableStateFlow(CommentsState())
    public val state: StateFlow<CommentsState> = _state
    private val puller = PagePuller(scope, autoload, busy, firstPageIgnoresBusy = true) { scope.launch { more() } }

    init {
        sync()
    }

    override val end: StateFlow<ListEnd> get() = puller.end
    override val loaded: StateFlow<Int> get() = puller.loaded
    override val more: StateFlow<Boolean> get() = puller.more
    override fun nearEnd(): Unit = puller.nearEnd()

    /** The next page now (also the retry after a failure), even when paused. */
    override fun loadMore(): Unit = puller.loadMore()

    private fun sync() = _state.value.let { puller.update(!it.end && !it.failed, it.loading, it.threads.size) }
    private var next: String? = null
    private val ids = HashSet<String>()

    public suspend fun more() {
        val s = _state.value
        if (s.loading || s.end) return
        _state.value = s.copy(loading = true, failed = false)
        sync()
        val page = load(next) ?: return _state.update { it.copy(loading = false, failed = true) }.also { sync() }
        // why: a source that repeats a cursor would page forever; an empty page or a repeated cursor ends the list
        val repeated = page.nextCursor != null && page.nextCursor == next
        next = page.nextCursor
        val fresh = page.items.filter { ids.add(it.id) }.map { CommentThread(it) }
        _state.update { it.copy(threads = it.threads + fresh, loading = false, end = next == null || repeated || page.items.isEmpty()) }
        sync()
    }

    public suspend fun toggleReplies(id: String) {
        val t = thread(id) ?: return
        if (t.expanded) return change(id) { it.copy(expanded = false) }
        change(id) { it.copy(expanded = true) }
        if (t.replies.isEmpty()) loadReplies(id, t.comment.repliesCursor)
    }

    public suspend fun moreReplies(id: String) {
        val t = thread(id) ?: return
        if (t.loadingReplies) return
        val cursor = if (t.replies.isEmpty()) t.comment.repliesCursor else t.repliesNext
        loadReplies(id, cursor ?: return)
    }

    private suspend fun loadReplies(id: String, cursor: String?) {
        if (cursor == null) return
        change(id) { it.copy(loadingReplies = true, repliesFailed = false) }
        val page = load(cursor) ?: return change(id) { it.copy(loadingReplies = false, repliesFailed = true) }
        change(id) { t ->
            val known = t.replies.mapTo(HashSet()) { it.id }
            t.copy(replies = t.replies + page.items.filter { known.add(it.id) }, repliesNext = page.nextCursor?.takeIf { it != cursor }, loadingReplies = false)
        }
    }

    // why: user-triggered (comments opening or scrolling); a page the source cannot give shows as failed, whatever it throws
    private suspend fun load(cursor: String?): Page<Comment>? = runCatchingExceptions { fetch(cursor) }.getOrNull()

    private fun thread(id: String) = _state.value.threads.firstOrNull { it.comment.id == id }

    private fun change(id: String, f: (CommentThread) -> CommentThread) = _state.update { s -> s.copy(threads = s.threads.map { if (it.comment.id == id) f(it) else it }) }
}
