package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The works that a source found among what a creator published, the one with the newest entry first. */
public data class CreatorWorks(
    /** Each with the count of the entries found in each of its sections. */
    val works: List<Series> = emptyList(),
    /** When the oldest of what was read was published; null when nothing was read yet. */
    val readBackToMillis: Long? = null,
    /** Everything the creator published was read, so no entry can be missing. */
    val complete: Boolean = false,
)

/** A source that says of no work what belongs to it, and puts the entries it reads together by their names. */
public interface WorkSource {
    /** What was read so far, again each time that is more; null for a creator whose entries are not put together. It reads nothing by itself. */
    public fun works(creatorId: String): Flow<CreatorWorks?>

    /** Reads what is new, and with [further] also what is older than was read before. It returns once that is read, and [works] tells of it on the way. */
    public suspend fun read(creatorId: String, further: Boolean = false)
}

/** [works] is null for a creator whose entries are not put together. */
public data class WorksState(
    val works: CreatorWorks? = null,
    val loading: Boolean = false,
    /** What is on its way is what is older than was read before. */
    val loadingOlder: Boolean = false,
    val error: String? = null,
)

/** The works of one creator as they are read. Not thread-safe: call from one dispatcher (the UI's). */
public class ChannelWorks internal constructor(private val scope: CoroutineScope, works: Flow<CreatorWorks?>, private val read: suspend (further: Boolean) -> Unit) {
    private class Reading(val on: Boolean = false, val further: Boolean = false, val error: String? = null)

    private val reading = MutableStateFlow(Reading())
    private var job: Job? = null

    // why: a page that is only behind another one for a while keeps what it shows
    public val state: StateFlow<WorksState> = combine(works, reading) { w, r -> WorksState(w, r.on, r.further && r.on, r.error) }.stateIn(scope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), WorksState())

    /** Reads what is new unless that is on its way or just failed. */
    public fun start() {
        if (!reading.value.on && reading.value.error == null) load(further = false)
    }

    /** Reads what is new, also after a failure. */
    public fun refresh() {
        if (!reading.value.on) load(further = false)
    }

    /** Reads what is older than was read before; the job ends with it, whether it worked or not. */
    public fun readOlder(): Job = job?.takeIf { it.isActive && reading.value.further } ?: load(further = true)

    private fun load(further: Boolean): Job {
        job?.cancel()
        reading.value = Reading(on = true, further)
        return scope.launch {
            val failure = runCatchingExceptions { read(further) }.exceptionOrNull()
            reading.value = Reading(error = failure?.errorText())
        }.also { job = it }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
