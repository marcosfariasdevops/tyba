package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.extension.callSource
import io.gitlab.marcosfariasdev.tyba.core.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** True when [source] is installed and its bundle implements `comments` (API 1.18.0). */
public suspend fun Library.hasComments(source: String, sourceId: String?): Boolean =
    runCatching { callSourceOrNull(source, sourceId) { it.hasComments() } == true }.getOrDefault(false)

/** The comments of [itemId] below the video, paged by the source; replies load per thread. */
public fun Library.commentThreads(source: String, sourceId: String?, itemId: String): CommentThreads =
    CommentThreads { cursor -> callSource(source, sourceId) { it.comments(itemId, cursor) } ?: Page(emptyList()) }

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
 * Comments of one item: [more] appends the next page, [toggleReplies] expands a thread (loading its first page of replies once)
 * or collapses it, [moreReplies] appends a thread's next replies page.
 * Thread-confined: call from one coroutine (the UI's). [fetch] errors never escape; they set the failed flags.
 */
public class CommentThreads(private val fetch: suspend (cursor: String?) -> Page<Comment>) {
    private val _state = MutableStateFlow(CommentsState())
    public val state: StateFlow<CommentsState> = _state
    private var next: String? = null
    private val ids = HashSet<String>()

    public suspend fun more() {
        val s = _state.value
        if (s.loading || s.end) return
        _state.value = s.copy(loading = true, failed = false)
        val page = load(next) ?: return _state.update { it.copy(loading = false, failed = true) }
        // why: a source that repeats a cursor would page forever; an empty page or a repeated cursor ends the list
        val repeated = page.nextCursor != null && page.nextCursor == next
        next = page.nextCursor
        val fresh = page.items.filter { ids.add(it.id) }.map { CommentThread(it) }
        _state.update { it.copy(threads = it.threads + fresh, loading = false, end = next == null || repeated || page.items.isEmpty()) }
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

    private suspend fun load(cursor: String?): Page<Comment>? = try {
        fetch(cursor)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun thread(id: String) = _state.value.threads.firstOrNull { it.comment.id == id }

    private fun change(id: String, f: (CommentThread) -> CommentThread) =
        _state.update { s -> s.copy(threads = s.threads.map { if (it.comment.id == id) f(it) else it }) }
}
