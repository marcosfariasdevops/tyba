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
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

// why: what the reader has on its way while a chapter is read online (the page on screen, the one beside it and two more ahead), under the five
// requests OkHttp sends to one host
internal const val PAGES_AT_ONCE = 4

private const val BUSY_PAUSE_MILLIS = 1_000L

// why: a longer wait is for the queue, which tries the chapter again later
private const val MAX_BUSY_PAUSE_MILLIS = 30_000L

// why: long enough that a source that loses pages whenever they go beside each other is asked for them so about once in 65 pages
private const val MOST_ALONE = 64

// why: such a source may let its requests hang until they time out, and then trying again costs at most a twentieth of the time
private const val ALONE_PER_LOSS = 20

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
 * timeout it ends once [PAGES_AT_ONCE] pages in a row arrived alone, or the gate has no page on its way. The row doubles each time it was
 * completed, up to [MOST_ALONE], and a longer row also lasts [ALONE_PER_LOSS] times as long as the page that failed took to fail. It is
 * [PAGES_AT_ONCE] again once [MOST_ALONE] pages arrived with none lost beside others.
 */
internal class PageGate(private val clock: TimeSource.WithComparableMarks = TimeSource.Monotonic) {
    /** One for each page on its way. */
    val places = Semaphore(PAGES_AT_ONCE)
    private val alone = Mutex()
    private val state = MutableStateFlow(State())

    /**
     * [openAt]: when the source may be asked again, null while requests go beside each other; [refused]: whether the server said so, which lasts;
     * [inside]: how many pages are in [fetch]; [beside]: how many of them go beside each other; [asked]: how many ever did; [arrived]: how many
     * pages did since [openAt] last changed between null and a time, or since one failed alone; [needed]: how many have to arrive alone,
     * and [together]: from when on that is enough.
     */
    private data class State(
        val openAt: ComparableTimeMark? = null,
        val refused: Boolean = false,
        val inside: Int = 0,
        val beside: Int = 0,
        val asked: Long = 0,
        val arrived: Int = 0,
        // why: no more than this many pages wait at a time, so each that failed beside others is asked again before the row is complete
        val needed: Int = PAGES_AT_ONCE,
        val together: ComparableTimeMark? = null,
    ) {
        /** Requests go beside each other again. */
        fun opened() = copy(openAt = null, arrived = 0, together = null)
    }

    /** Runs [page] when its turn comes. It gives whether it asked the source for anything, since only a page that was asked for counts as arrived. */
    suspend fun fetch(page: suspend () -> Boolean): Boolean {
        state.update { it.copy(inside = it.inside + 1) }
        try {
            while (true) {
                val before = state.getAndUpdate { if (it.openAt == null) it.copy(beside = it.beside + 1, asked = it.asked + 1) else it }
                if (before.openAt == null) return besideOthers(before, page)
                // why: pages may go beside each other again by the time this one is first in line
                alone.withLock { if (state.value.openAt != null) return byItself(page) }
            }
        } finally {
            state.update {
                val left = it.copy(inside = it.inside - 1)
                if (left.inside == 0 && left.openAt != null && !left.refused) left.opened() else left
            }
        }
    }

    private suspend fun besideOthers(before: State, page: suspend () -> Boolean): Boolean {
        val start = clock.markNow()
        try {
            val first = runCatchingExceptions { page() }.onSuccess { if (it) arrived() }
            val failure = first.exceptionOrNull() ?: return first.getOrThrow()
            // why: a chapter that is stopped says nothing about the server, whatever its requests end with
            currentCoroutineContext().ensureActive()
            val pause = busyMillis(failure)
            if (pause != null) hold(pause, refused = true)
            // why: with nothing beside it, this is what one page at a time would have met
            val hadCompany = before.beside > 0 || state.value.asked > before.asked + 1
            if (!hadCompany || !mayArriveAlone(failure) || (pause ?: 0) > MAX_BUSY_PAUSE_MILLIS) throw failure
            hold(0, refused = failure is HttpStatusException, took = start.elapsedNow())
        } finally {
            state.update { it.copy(beside = it.beside - 1) }
        }
        return alone.withLock { byItself(page) }
    }

    /** Asks for [page] once nothing goes beside it and the pause is over; the caller holds [alone]. */
    private suspend fun byItself(page: suspend () -> Boolean): Boolean {
        val now = state.first { it.beside == 0 }
        now.openAt?.let { delay(-it.elapsedNow()) }
        return runCatchingExceptions { page() }
            .onSuccess { if (it) arrived() }
            .onFailure { e ->
                state.update { it.copy(arrived = 0) }
                busyMillis(e)?.let { hold(it, refused = true) }
            }
            .getOrThrow()
    }

    /** Counts a page that arrived, and lets requests go beside each other again when it completes the row. */
    private fun arrived() = state.update {
        val arrived = it.arrived + 1
        when {
            it.openAt == null -> it.copy(arrived = arrived, needed = if (arrived < MOST_ALONE) it.needed else PAGES_AT_ONCE)

            // why: one that was on its way beside the page that failed did not arrive alone
            it.refused || it.beside > 0 -> it

            arrived < it.needed || it.together?.hasPassedNow() == false -> it.copy(arrived = arrived)

            else -> it.opened().copy(needed = minOf(it.needed * 2, MOST_ALONE))
        }
    }

    /** Stops requests from going beside each other, and asks nothing for [millis]; [took]: how long the page took to fail. */
    private fun hold(millis: Long, refused: Boolean, took: Duration = Duration.ZERO) {
        val now = clock.markNow()
        val until = now + minOf(millis, MAX_BUSY_PAUSE_MILLIS).milliseconds
        state.update {
            val together = if (it.needed > PAGES_AT_ONCE) now + took * ALONE_PER_LOSS else now
            it.copy(openAt = maxOf(it.openAt ?: until, until), refused = it.refused || refused, arrived = 0, together = maxOf(it.together ?: together, together))
        }
    }
}
