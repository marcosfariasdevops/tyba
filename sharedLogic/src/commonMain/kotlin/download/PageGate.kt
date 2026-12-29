package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

// why: what the reader has on its way while a chapter is read online (the page on screen, the one beside it and two more ahead), under the five
// requests OkHttp sends to one host
internal const val PAGES_AT_ONCE = 4

private const val BUSY_PAUSE_MILLIS = 1_000L

// why: a longer wait is for the queue, which tries the chapter again later
private const val MAX_BUSY_PAUSE_MILLIS = 30_000L

private val busy = setOf(HttpStatusCode.TooManyRequests.value, HttpStatusCode.ServiceUnavailable.value)

private val gone = setOf(HttpStatusCode.NotFound.value, HttpStatusCode.Gone.value)

/** How long the server asks to be left alone after [failure]; null when it did not say that it is busy. */
private fun busyMillis(failure: Throwable): Long? = (failure as? HttpStatusException)?.takeIf { it.status in busy }?.let { it.retryAfterMillis ?: BUSY_PAUSE_MILLIS }

/** Whether a page that ended with [failure] beside others may arrive when it is asked for alone. */
private fun mayArriveAlone(failure: Throwable): Boolean = failure !is LocalFileException && (failure as? HttpStatusException)?.status !in gone

/**
 * The pages one source is asked for at once, by all its chapters together: [PAGES_AT_ONCE] until a page fails beside others or the source says
 * that it is busy (429, 503), then one at a time. A page that failed beside others is asked once more, alone, after every request made before
 * that has ended and the pause is over. One at a time lasts as long as this does after an answer from the server; after a lost connection or a
 * timeout it ends once the gate has no page on its way.
 */
internal class PageGate {
    /** One for each page on its way. */
    val places = Semaphore(PAGES_AT_ONCE)
    private val alone = Mutex()
    private val state = MutableStateFlow(State())

    /**
     * [openAt]: when the source may be asked again, null while requests go beside each other; [refused]: whether the server said so, which lasts;
     * [inside]: how many pages are in [fetch]; [beside]: how many of them go beside each other; [asked]: how many ever did.
     */
    private data class State(
        val openAt: TimeSource.Monotonic.ValueTimeMark? = null,
        val refused: Boolean = false,
        val inside: Int = 0,
        val beside: Int = 0,
        val asked: Long = 0,
    )

    suspend fun <T> fetch(page: suspend () -> T): T {
        val before = state.getAndUpdate {
            val inside = it.copy(inside = it.inside + 1)
            if (it.openAt == null) inside.copy(beside = it.beside + 1, asked = it.asked + 1) else inside
        }
        try {
            if (before.openAt == null) {
                try {
                    val first = runCatchingExceptions { page() }
                    val failure = first.exceptionOrNull() ?: return first.getOrThrow()
                    // why: a chapter that is stopped says nothing about the server, whatever its requests end with
                    currentCoroutineContext().ensureActive()
                    val pause = busyMillis(failure)
                    if (pause != null) hold(pause, refused = true)
                    // why: with nothing beside it, this is what one page at a time would have met
                    val hadCompany = before.beside > 0 || state.value.asked > before.asked + 1
                    if (!hadCompany || !mayArriveAlone(failure) || (pause ?: 0) > MAX_BUSY_PAUSE_MILLIS) throw failure
                    hold(0, refused = failure is HttpStatusException)
                } finally {
                    state.update { it.copy(beside = it.beside - 1) }
                }
            }
            return alone.withLock {
                val now = state.first { it.beside == 0 }
                now.openAt?.let { delay(-it.elapsedNow()) }
                runCatchingExceptions { page() }.onFailure { e -> busyMillis(e)?.let { hold(it, refused = true) } }.getOrThrow()
            }
        } finally {
            state.update {
                val left = it.copy(inside = it.inside - 1)
                if (left.inside == 0 && !left.refused) left.copy(openAt = null) else left
            }
        }
    }

    /** Stops requests from going beside each other, and asks nothing for [millis]. */
    private fun hold(millis: Long, refused: Boolean) {
        val until = TimeSource.Monotonic.markNow() + minOf(millis, MAX_BUSY_PAUSE_MILLIS).milliseconds
        state.update { it.copy(openAt = maxOf(it.openAt ?: until, until), refused = it.refused || refused) }
    }
}
