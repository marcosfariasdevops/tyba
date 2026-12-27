package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

// why: what the reader has on its way while a chapter is read online (the page on screen, the one beside it and two more ahead), under the five
// requests OkHttp sends to one host
internal const val PAGES_AT_ONCE = 4

private const val BUSY_PAUSE_MILLIS = 1_000L

// why: a longer wait is for the queue, which tries the chapter again later
private const val MAX_BUSY_PAUSE_MILLIS = 30_000L

/**
 * The pages one source is asked for at once, by all its chapters together: [PAGES_AT_ONCE] until it says that it is busy (429, 503), then one
 * at a time for as long as this lasts. A page it refused while others were asked beside it is asked once more, alone, after the pause.
 */
internal class PageGate {
    /** One for each page on its way. */
    val places = Semaphore(PAGES_AT_ONCE)
    private val alone = Mutex()

    /** When the source may be asked again; null while it never was busy. */
    private val openAt = MutableStateFlow<TimeMark?>(null)

    suspend fun <T> fetch(page: suspend () -> T): T {
        if (openAt.value == null) {
            try {
                return page()
            } catch (e: ServerBusyException) {
                val asked = e.retryAfterMillis ?: BUSY_PAUSE_MILLIS
                openAt.value = TimeSource.Monotonic.markNow() + minOf(asked, MAX_BUSY_PAUSE_MILLIS).milliseconds
                if (asked > MAX_BUSY_PAUSE_MILLIS) throw e
            }
        }
        return alone.withLock {
            openAt.value?.let { delay(-it.elapsedNow()) }
            page()
        }
    }
}
