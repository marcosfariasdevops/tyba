package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Silent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceSilence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isNoAnswer
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Fetches of RSS feeds at once to one host. */
// why: what a round sent to one host at most before it fetched from more hosts at once, so feeds that all sit on one host wait no longer and the host gets no more
internal const val FEEDS_PER_HOST: Int = 4

/** Fetches of RSS feeds at once over all hosts: where a round starts, and the fewest it falls back to. */
// why: on a link of 100 kbit/s 24 feeds of 43 KB came through 4 at a time, and every one of them timed out 8 at a time (#1990)
internal const val FEEDS_LEAST: Int = 4

/** The most at once. */
// why: 32 still end a round sooner (#1990), but leave only half of the 64 requests that the HTTP client runs at once to the screen, and hold more feeds in memory
internal const val FEEDS_MOST: Int = 16

/** A feed with this many entries, some 2 MB, is large: it counts as a slow one, and the round after fetches no more than [LARGE_AT_ONCE] of them at once. */
internal const val LARGE_FEED: Int = 1_000

// why: a round fetched this many at once before it knew of large ones, and with 16 answers of 7 MB in memory an app with a heap of 256 MB runs out of it
internal const val LARGE_AT_ONCE: Int = 4

/** The same for feeds that may be large, since no round has read them yet. */
internal const val UNREAD_AT_ONCE: Int = 8

// why: a connection that says nothing for 10 s times out. A quick fetch makes room for 3 more, so at most 4 times as many wait for one link, and one
// that is not slow for 1 more, so at most twice as many: neither waits 10 s
private val QUICK_FETCH = 2.seconds
private val SLOW_FETCH = 5.seconds

/** Calls in a row with no answer after which a round gives a source up. */
internal const val SILENT_CALLS: Int = 3

/** The same for the RSS feeds together. */
// why: they sit on many hosts, so only more of them in a row than one host has calls says that nothing answers
internal const val SILENT_FEEDS: Int = 2 * FEEDS_PER_HOST

/** The stored error of a channel that was left out of a round because its source was given up. */
internal const val SOURCE_SILENT: String = "Not checked: the source is not answering. The next refresh tries it again."

/**
 * How many fetches run at once: [least] to start with, more after each that ends soon, up to [most], and half after each that is slow or large, but
 * never under [least]. So a slow link or a busy device settles where nothing waits long enough to time out.
 */
internal class FetchLimit(private val least: Int = FEEDS_LEAST, private val most: Int = FEEDS_MOST, private val time: TimeSource = TimeSource.Monotonic) {
    private val gate = Semaphore(most, acquiredPermits = most - least)
    private val lock = newLock()

    /** What the limit is now. */
    var allowed: Int = least
        private set

    // permits the limit no longer allows, each kept back when a fetch ends
    private var excess = 0

    /** Runs [fetch] once there is room; [large] says after it whether what came was large. */
    suspend fun <T> run(large: () -> Boolean = { false }, fetch: suspend () -> T): T {
        gate.acquire()
        val start = time.markNow()
        try {
            return fetch()
        } finally {
            repeat(ended(start.elapsedNow(), large())) { gate.release() }
        }
    }

    /** Takes a fetch that ended into account; returns how many may start in its place. */
    private fun ended(took: Duration, large: Boolean): Int = lock.withLock {
        val before = allowed
        allowed = when {
            large || took >= SLOW_FETCH -> maxOf(least, before / 2)
            took >= QUICK_FETCH -> minOf(most, before + 1)
            else -> minOf(most, before + 3)
        }
        excess += before - allowed
        val start = 1 - excess
        excess = if (start > 0) 0 else excess - 1
        maxOf(0, start)
    }
}

/**
 * The RSS feeds of one round: how many are fetched at once, over all hosts and to one, and whether any answers. [before] are the hash codes of
 * those that were large when last read, null when no round has noted that.
 */
internal class FeedFetches(dispatcher: CoroutineDispatcher, private val before: Set<Int>?) {
    // why: a feed read into its tree takes several times its size in memory, so no more are read at once than were before more were fetched at once.
    private val reading = try {
        dispatcher.limitedParallelism(FEEDS_LEAST)
    } catch (ignored: UnsupportedOperationException) {
        // why: an unconfined dispatcher (a test's) has no threads to limit
        dispatcher
    }
    private val limit = FetchLimit()
    private val hosts = concurrentMap<String, Semaphore>()
    private val largeOnes = Semaphore(LARGE_AT_ONCE)
    private val unreadOnes = Semaphore(UNREAD_AT_ONCE)
    private val read = concurrentMap<Int, Boolean>()
    private val silent = AtomicInt(0)

    /** Whether so many feeds in a row did not answer that the rest are left for the next round. */
    val allSilent: Boolean get() = silent.load() >= SILENT_FEEDS

    /** Which feeds are large after the round: those it read, and what was known of the others. */
    val large: Set<Int> get() = before.orEmpty().filterTo(HashSet()) { it !in read } + read.filterValues { it }.keys

    // why: the host's turn comes first, so feeds that wait for a busy host take no fetch from the others
    suspend fun run(sub: Subscription, fetch: suspend () -> Unit): Unit = hosts.getOrCreate(feedHost(sub.creatorId)) { Semaphore(FEEDS_PER_HOST) }.withPermit {
        val feed = sub.creatorId.hashCode()
        val fetched = suspend { limit.run(large = { read[feed] == true }) { withContext(reading) { fetch() } } }
        when {
            before == null || sub.lastRefreshMillis == null || sub.failed -> unreadOnes.withPermit { fetched() }
            feed in before -> largeOnes.withPermit { fetched() }
            else -> fetched()
        }
    }

    /** The feed at [feedUrl] was answered, with [items] to store; none says nothing of its size. */
    fun heard(feedUrl: String, items: Int) {
        silent.store(0)
        if (items > 0) read[feedUrl.hashCode()] = items >= LARGE_FEED
    }

    /** A feed failed with [error]; returns whether that was no answer. */
    fun failed(error: Throwable): Boolean {
        if (error.isNoAnswer()) silent.incrementAndFetch() else silent.store(0)
        return error.isNoAnswer()
    }

    /** The host a feed's requests go to, before any redirect; the URL itself when it has none. */
    private fun feedHost(feedUrl: String): String = runCatching { Url(feedUrl).host.lowercase() }.getOrDefault(feedUrl)
}

/**
 * What a round heard and did not hear, to tell a source that does not answer from a device that lost its connection. Every call gets a number as it
 * starts; when calls that started after a source fell silent were answered, the connection works and the silence is the source's.
 */
internal class RoundEcho {
    private val lock = newLock()
    private var asked = 0
    private var answered = 0
    private val silent = HashMap<String, Int>()

    /** The number of a call that starts now. */
    fun ask(): Int = lock.withLock { ++asked }

    fun answered(call: Int): Unit = lock.withLock { answered = maxOf(answered, call) }

    fun silent(source: String, call: Int): Unit = lock.withLock { silent[source] = call }

    /**
     * Whether only [source] is silent, from its call [since] on: calls that started later were answered, and no other source has waited in vain since
     * the last of those. With no other source there is nothing to tell by, so it is false.
     */
    fun onlySilent(source: String, since: Int): Boolean = lock.withLock { answered > since && silent.none { (other, call) -> other != source && call > answered } }
}

/**
 * One source's calls of a round that got no answer, after what the rounds before heard of it ([before]).
 * It says when to stop asking, since a source that is down takes a timeout for every channel.
 */
internal class SourceHearing(private val before: Silent?) {
    private var inARow = 0

    /** Whether the source answered in this round. */
    var answered = false
        private set

    /** The first call in a row with no answer. */
    var silentFrom = 0
        private set

    fun heard() {
        inARow = 0
        answered = true
    }

    /**
     * Takes down that [call] had no answer; [again]: it was for a channel that had none before either. Returns whether the round has asked enough:
     * after [SILENT_CALLS] in a row, or after one where it is known already that the source, or such channels, do not answer.
     */
    fun missed(call: Int, again: Boolean): Boolean {
        if (inARow++ == 0) silentFrom = call
        val known = channelsOnly(again) || (before == Silent.SOURCE && !answered)
        return inARow >= if (known) 1 else SILENT_CALLS
    }

    /** Whether the silence is that of channels which had no answer before, on a source that answers for others. */
    fun channelsOnly(again: Boolean): Boolean = again && (answered || before == Silent.CHANNELS)

    /** What of the source is silent as far as its own answers tell. */
    val silent: Silent get() = if (answered) Silent.CHANNELS else before ?: Silent.UNSURE
}

/** Whether this channel had no answer when it was last asked, as far as [silence] of its source tells. */
internal fun Subscription.unanswered(silence: SourceSilence?): Boolean = silence != null && failed && (lastRefreshMillis ?: 0) >= silence.sinceMillis

/**
 * This list with the [unanswered] channels at its end, the longest unasked first: one that never answers holds up no other, and where only one of
 * them is asked it is another one each round.
 */
internal fun List<Subscription>.unansweredLast(silences: Map<String, SourceSilence?>): List<Subscription> {
    val (silent, first) = partition { it.unanswered(silences[it.source]) }
    return first + silent.sortedBy { it.lastRefreshMillis }
}
