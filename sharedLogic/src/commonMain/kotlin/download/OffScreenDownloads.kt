package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** What is left of the time off the screen when the downloads stop, for a clean end. */
private const val STOP_MILLIS = 8_000L

/** How long the downloads have to hand over to the system what it may go on with. */
private const val HAND_OVER_MILLIS = 1_000L
private const val LOOK_EVERY_MILLIS = 1_000L

/** The part of the download queue that a platform which suspends the app needs. */
public interface DownloadQueue {
    /** True while a row runs or is queued. */
    public fun pending(): Flow<Boolean>

    /** Stops what needs the app itself, as if it had not started, until [goOn]. */
    public suspend fun hold()
    public suspend fun goOn()
}

/** What the platform allows an app that left the screen. */
public interface OffScreenTime {
    /** Asks to be left running until the function it returns is called. */
    public fun stayAwake(): () -> Unit

    /** How long the app may still run, in milliseconds; without an end while it plays. */
    public fun leftMillis(): Long
}

/**
 * [queue] on a platform that suspends the app soon after it leaves the screen (iOS, docs/downloads.md): it runs for as long as [time] allows and
 * stops before that ends, so nothing breaks off halfway.
 */
public class OffScreenDownloads(private val queue: DownloadQueue, private val time: OffScreenTime) {
    private data class Now(val needed: Boolean, val working: Boolean, val wakes: Int)

    private val working = MutableStateFlow(false)
    private val wakes = MutableStateFlow(0)

    /** True while nothing here keeps the app from being suspended. */
    private val settled = MutableStateFlow(true)

    private val _ending = MutableStateFlow(false)

    /** True shortly before the queue stops, and for as long as it is stopped. */
    public val ending: StateFlow<Boolean> = _ending.asStateFlow()

    /** The system let the app run for a moment, off the screen. */
    public fun woken(): Unit = wakes.update { it + 1 }

    /** Runs the queue in a longer task of the system's until nothing is left. Cancelled when the task's time is over, it returns once the queue has stopped. */
    public suspend fun work() {
        settled.value = false
        working.value = true
        try {
            queue.pending().first { !it }
        } finally {
            working.value = false
            withContext(NonCancellable) { settled.first { it } }
        }
    }

    /** Runs the queue while the app is [needed] (on the screen, playing) or at [work], and for as long as it may after that. [onHeld]: it stopped with downloads left. */
    public suspend fun run(needed: Flow<Boolean>, onHeld: () -> Unit) {
        var worked = false
        combine(needed.distinctUntilChanged(), working, wakes, ::Now).collectLatest { now ->
            if (now.needed || now.working) {
                worked = now.working
                _ending.value = false
                queue.goOn()
                settled.value = now.needed
                return@collectLatest
            }
            // why: at the end of a task its time is over, whatever the system says is left
            val stopNow = worked
            worked = false
            settled.value = false
            val sleep = time.stayAwake()
            try {
                if (!stopNow) {
                    _ending.value = false
                    queue.goOn()
                    while (queue.pending().first() && time.leftMillis() > STOP_MILLIS) delay(LOOK_EVERY_MILLIS)
                }
                _ending.value = true
                if (queue.pending().first()) delay(HAND_OVER_MILLIS)
                // why: an app that comes back while this runs goes on from the end of it, not from half of it
                withContext(NonCancellable) { queue.hold() }
                if (queue.pending().first()) onHeld()
            } finally {
                settled.value = true
                sleep()
            }
        }
    }
}

/** Each download the user asked for, as it finishes. */
public fun Flow<List<DownloadEntry>>.finished(): Flow<DownloadEntry> = flow {
    var open = emptySet<String>()
    collect { rows ->
        rows.filter { it.status == DownloadStatus.DONE && it.kind == DownloadKind.MANUAL && it.key in open }.forEach { emit(it) }
        open = rows.filter { it.status != DownloadStatus.DONE }.map { it.key }.toSet()
    }
}
