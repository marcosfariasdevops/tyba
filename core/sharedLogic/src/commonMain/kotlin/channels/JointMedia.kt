package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private const val POSTS = 60
private const val AT_ONCE = 4
private const val MORE = "more"

/**
 * The media of all of [creators] as one list by date, for a [ChannelMedia]: a page without a cursor starts over. Each creator is asked for a
 * page only when the posts it already gave run out. One that fails is left out until the others have nothing more, and then asked again: the
 * list only ends once all have, and one that is still failing says so. One that lets nobody in ([ChannelClosed]) stays out, unless all do.
 */
internal class JointMedia(private val creators: suspend () -> List<String>, private val page: suspend (creatorId: String, filter: MediaFilter, oldestFirst: Boolean, cursor: String?) -> MediaPage) {
    private class Part(val creatorId: String) {
        val posts = ArrayDeque<MediaPost>()
        var cursor: String? = null
        var done = false
        var failure: Throwable? = null

        /** It may answer another time. */
        val failed get() = failure.let { it != null && it !is ChannelClosed }

        fun retry() {
            done = false
            failure = null
        }
    }

    private var parts = emptyList<Part>()

    suspend fun page(filter: MediaFilter, oldestFirst: Boolean, cursor: String?): MediaPage {
        val now = if (cursor == null) creators().map(::Part) else parts
        // why: asking again goes on from where each one stopped
        if (now.all { it.posts.isEmpty() && it.done }) now.filter { it.failed }.forEach { it.retry() }
        val order = if (oldestFirst) compareBy<Part> { it.posts.first().publishedAtMillis } else compareByDescending { it.posts.first().publishedAtMillis }
        val found = mutableListOf<MediaPost>()
        while (found.size < POSTS) {
            fill(now, filter, oldestFirst)
            found += now.filter { it.posts.isNotEmpty() }.minWithOrNull(order)?.posts?.removeFirst() ?: break
        }
        if (found.isEmpty()) (now.firstOrNull { it.failed } ?: now.firstOrNull().takeIf { now.all { it.failure != null } })?.failure?.let { throw it }
        // why: only now, so that a first page that fails leaves the list it was to replace as it was
        parts = now
        return MediaPage(found, MORE.takeIf { now.any { it.posts.isNotEmpty() || !it.done || it.failed } })
    }

    /** Asks each of [parts] that has nothing left to show for its next page, a few at once. */
    private suspend fun fill(parts: List<Part>, filter: MediaFilter, oldestFirst: Boolean) {
        val empty = parts.filter { it.posts.isEmpty() && !it.done }
        if (empty.isEmpty()) return
        val slots = Semaphore(AT_ONCE)
        coroutineScope { empty.map { part -> async { slots.withPermit { part.next(filter, oldestFirst) } } }.awaitAll() }
    }

    private suspend fun Part.next(filter: MediaFilter, oldestFirst: Boolean) {
        while (posts.isEmpty() && !done) {
            runCatchingExceptions { page(creatorId, filter, oldestFirst, cursor) }.fold(
                onSuccess = { next ->
                    posts += next.posts
                    cursor = next.nextCursor
                    done = next.nextCursor == null
                },
                onFailure = { e ->
                    failure = e
                    done = true
                },
            )
        }
    }
}
