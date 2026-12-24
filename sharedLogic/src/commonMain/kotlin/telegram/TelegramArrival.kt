package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val MEGABYTE = 1024L * 1024
private val LAST_WORD = 5.seconds

/** How much a [TelegramArrival] asks for and how it tries again. */
internal class TelegramArrivalRules(
    /** What is fetched ahead of the reader; the next part is asked for once half of it is used. */
    val ahead: Long = 16 * MEGABYTE,
    /** A reader this close behind what arrives waits for it instead of starting a fetch of its own. */
    val near: Long = 2 * MEGABYTE,
    /** Failures in a row before it gives up. */
    val tries: Int = 3,
    val pause: Duration = 1.seconds,
    /** The longest wait Telegram may ask for before it counts as a failure to tell the person. */
    val patience: Duration = 1.minutes,
)

/**
 * Cuts the media kept on this device once nothing plays from it: what plays is as old as when it was last watched, and would go first. An item
 * plays from [began] to [ended], also while it tries again after a failure.
 */
internal class TelegramLeftovers {
    private val playing = MutableStateFlow(emptySet<TelegramArrival>())
    private val cutting = Mutex()

    suspend fun began(item: TelegramArrival) = cutting.withLock { playing.update { it + item } }

    /** Cuts with [client], if there is one; without one the next run does it. */
    suspend fun ended(item: TelegramArrival, client: TelegramClient? = null) {
        if (item !in playing.getAndUpdate { it - item } || client == null) return
        lastWord { cutting.withLock { if (playing.value.isEmpty()) client.trimCache() } }
    }
}

/** Runs [ask] also when what asks was cancelled, and lets it fail. */
private suspend fun lastWord(ask: suspend () -> Unit) {
    withContext(NonCancellable) {
        // why: a library that closes meanwhile may never answer
        withTimeoutOrNull(LAST_WORD) {
            try {
                ask()
            } catch (_: IOException) {
                // why: the run is over and its requests with it, and the next run cuts the cache too
            }
        }
    }
}

/** How a [TelegramArrival] goes: how many bytes of it are on this device, and the [failure] that ended it. */
internal data class TelegramProgress(val arrived: Long = 0, val failure: IOException? = null)

/**
 * One file of [size] bytes of the message [message] in [channel], read while it arrives. It asks for a few megabytes ahead of whoever reads and
 * nothing before that, so a file nobody opens costs nothing. The library may stop and start again underneath, and a lost connection is waited for:
 * the readers notice neither. [close] ends all of it.
 */
internal class TelegramArrival(
    private val telegram: Telegram,
    private val channel: Long,
    private val message: Long,
    private val file: Long,
    override val size: Long,
    private val scope: CoroutineScope,
    private val leftovers: TelegramLeftovers,
    private val rules: TelegramArrivalRules = TelegramArrivalRules(),
) : ArrivingFile,
    AutoCloseable {
    /** [news] changes whenever a reader that waits should look again. */
    private data class Now(val file: TelegramFile? = null, val news: Long = 0, val closed: Boolean = false)

    private class Aim(val range: LongRange, val by: Reader)

    /** [file] stopped answering with [error]. */
    private class Lost(val file: TelegramFile, val error: IOException)

    private val now = MutableStateFlow(Now())
    private val _progress = MutableStateFlow(TelegramProgress())
    val progress: StateFlow<TelegramProgress> = _progress

    /** Whether it still arrives, or can. */
    val isGoing: Boolean get() = progress.value.failure == null && !now.value.closed

    /** What is being fetched, and for which reader; the newest reader that waits decides. */
    private val aim = MutableStateFlow<Aim?>(null)
    private val lost = MutableStateFlow<Lost?>(null)
    private val steering = Mutex()
    private val starting = Mutex()
    private var keeping: Job? = null

    /** Failures since something last arrived. */
    @Volatile private var failures = 0

    /** Reads that failed since one last worked: what they lose arrives again, which must not count as going on. */
    @Volatile private var failedReads = 0

    override suspend fun open(range: LongRange): ArrivingReader = open(range, behind = false)

    /** Like [open], for a reader that goes on only with what those who play leave. */
    suspend fun openBehind(range: LongRange): ArrivingReader = open(range, behind = true)

    private suspend fun open(range: LongRange, behind: Boolean): ArrivingReader {
        starting.withLock { if (keeping == null && !now.value.closed) keeping = scope.launch { keep() } }
        // why: it may have closed in between, with nothing to cancel yet
        if (now.value.closed) keeping?.cancel()
        return Reader(minOf(range.last + 1, size), behind)
    }

    private fun wake() = now.update { it.copy(news = it.news + 1) }

    private suspend fun keep() {
        leftovers.began(this)
        try {
            while (true) {
                val wait = try {
                    telegram.use { client -> arriveIn(client) }
                } catch (e: IOException) {
                    pauseAfter(e)
                }
                delay(wait ?: return)
            }
        } finally {
            leftovers.ended(this)
        }
    }

    /** One try, until it fails; returns how long to wait before the next. If this was the last one, the cache is cut while [client] still runs. */
    private suspend fun arriveIn(client: TelegramClient): Duration? = try {
        // why: looked up again in every run and after every failure, since what names a file to Telegram expires
        arrive(client, client.file(channel, message, file))
    } catch (e: IOException) {
        pauseAfter(e)
    } finally {
        if (now.value.closed || progress.value.failure != null) leftovers.ended(this, client)
    }

    /** Counts [e] and says how long to wait before the next try; null when it was the last one, which the readers then hear. */
    private fun pauseAfter(e: IOException): Duration? {
        now.update { it.copy(file = null) }
        val wait = pauseAfter(e, maxOf(++failures, failedReads))
        if (wait == null) {
            _progress.update { it.copy(failure = e.told()) }
            wake()
        }
        return wait
    }

    /** How long to wait after the [failures]th failure in a row, [e]; null when trying again is no use. */
    private fun pauseAfter(e: IOException, failures: Int): Duration? {
        val refusal = (e as? TelegramException)?.refusal
        return when {
            failures > rules.tries || e is TelegramGoneException || e is TelegramSignedOutException -> null
            refusal == TelegramRefusal.Channel || refusal == TelegramRefusal.Full || refusal == TelegramRefusal.Storage -> null
            refusal is TelegramRefusal.TooMany -> (refusal.wait ?: rules.pause).takeIf { it <= rules.patience }
            else -> rules.pause * failures
        }
    }

    private suspend fun arrive(client: TelegramClient, here: TelegramFile?): Nothing {
        if (here == null || here.size != size) throw TelegramGoneException("This file is not in its Telegram channel any more")
        try {
            coroutineScope {
                launch {
                    here.arrived.collect { bytes ->
                        if (bytes > progress.value.arrived) failures = 0
                        _progress.update { it.copy(arrived = bytes) }
                        wake()
                    }
                }
                launch {
                    client.step.first { it.isLast }
                    // why: a request of a run that is over may never be answered
                    throw IOException("The run of the library is over")
                }
                launch { throw lost.first { it?.file === here }?.error ?: IOException() }
                now.update { it.copy(file = here) }
                var fetching = false
                aim.collectLatest { wanted ->
                    if (wanted == null) {
                        if (fetching) here.stop()
                        fetching = false
                        return@collectLatest
                    }
                    fetching = true
                    here.fetch(wanted.range)
                    if (here.ready(wanted.range.first) == 0L) throw IOException("Telegram left out a part of the file")
                    aim.compareAndSet(wanted, null)
                    wake()
                }
            }
        } finally {
            lastWord { here.stop() }
        }
    }

    /** Asks for what [reader] needs at [position], of which [ready] bytes are here; [waited]: it asked before and still waits. */
    private suspend fun steer(reader: Reader, here: TelegramFile, position: Long, ready: Long, waited: Boolean) = steering.withLock {
        val next = position + ready
        if (next >= reader.end || ready >= rules.ahead / 2 || reader.done) return@withLock
        val other = aim.value
        if (other != null) {
            // why: who plays takes the fetch from who saves, also after a wait, and never the other way round; among equals, a reader that has
            // something to read, or that already had its turn, leaves it to who asked last
            if (reader.behind && !other.by.behind) return@withLock
            if ((waited || ready > 0) && other.by.behind == reader.behind) return@withLock
            if (next in other.range && next - other.range.first - here.ready(other.range.first) <= rules.near) return@withLock
        }
        aim.value = Aim(next until minOf(reader.end, next + rules.ahead), reader)
    }

    // why: a player and a download may both hit the same loss, which counts once
    private suspend fun lose(here: TelegramFile, error: IOException) = steering.withLock {
        if (lost.value?.file !== here) {
            failedReads++
            lost.value = Lost(here, error)
        }
    }

    /** Deletes what is here of it, unless some of it is being fetched. */
    suspend fun clear() = steering.withLock {
        try {
            if (aim.value == null) now.value.file?.delete()
        } catch (_: IOException) {
            // why: what stays is cut with the rest of the cache
        }
    }

    override fun close() {
        now.update { it.copy(closed = true) }
        keeping?.cancel()
    }

    private inner class Reader(val end: Long, val behind: Boolean) : ArrivingReader {
        @Volatile var done = false
            private set

        override suspend fun read(position: Long, into: ByteArray): Int {
            if (position >= end || into.isEmpty()) return if (into.isEmpty()) 0 else -1
            var waited = false
            while (true) {
                val seen = now.value
                progress.value.failure?.let { throw it }
                if (done || seen.closed) throw IOException("closed")
                val here = seen.file
                if (here != null) {
                    val read = try {
                        val ready = here.ready(position)
                        steer(this, here, position, ready, waited)
                        if (ready > 0) here.read(position, minOf(ready, into.size.toLong(), end - position).toInt()) else null
                    } catch (e: IOException) {
                        lose(here, e)
                        null
                    }
                    if (read != null && read.isNotEmpty()) {
                        failedReads = 0
                        read.copyInto(into)
                        return read.size
                    }
                    waited = true
                }
                now.first { it != seen }
            }
        }

        override fun close() {
            done = true
            aim.update { if (it?.by === this) null else it }
            wake()
        }
    }
}

/** This failure as the app says it: a channel that is not there takes its files with it. */
private fun IOException.told(): IOException = if (this is TelegramException && refusal == TelegramRefusal.Channel) TelegramGoneException("This Telegram channel is private now, or the account left it") else this
