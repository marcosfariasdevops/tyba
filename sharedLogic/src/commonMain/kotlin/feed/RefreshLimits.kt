package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Silent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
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

/** A feed of this many bytes is large: it counts as a slow one, and the round after fetches no more than [LARGE_AT_ONCE] of them at once. */
// why: 16 feeds under it hold no more memory than 4 of the largest that a round takes (8 MB)
internal const val LARGE_FEED: Int = 2 * 1024 * 1024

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
 * The RSS feeds of one round: how many are fetched at once, over all hosts and to one. [before] are the hash codes of those that were large when
 * last read, null when no round has noted that.
 */
internal class FeedFetches(dispatcher: CoroutineDispatcher, private val before: Set<Int>?, time: TimeSource = TimeSource.Monotonic) {
    // why: a feed read into its tree takes several times its size in memory, so no more are read at once than were before more were fetched at once.
    private val reading = try {
        dispatcher.limitedParallelism(FEEDS_LEAST)
    } catch (ignored: UnsupportedOperationException) {
        // why: an unconfined dispatcher (a test's) has no threads to limit
        dispatcher
    }
    private val limit = FetchLimit(time = time)
    private val hosts = concurrentMap<String, Semaphore>()
    private val largeOnes = Semaphore(LARGE_AT_ONCE)
    private val unreadOnes = Semaphore(UNREAD_AT_ONCE)
    private val read = concurrentMap<Int, Boolean>()

    /** Which feeds are large after the round: those it read, and what was known of the others. */
    val large: Set<Int> get() = before.orEmpty().filterTo(HashSet()) { it !in read } + read.filterValues { it }.keys

    // why: the host's turn comes first, so feeds that wait for a busy host take no fetch from the others
    suspend fun run(sub: Subscription, fetch: suspend () -> Unit): Unit = hosts.getOrCreate(feedHost(sub.creatorId)) { Semaphore(FEEDS_PER_HOST) }.withPermit {
        val fetched = suspend { limit.run(large = { read[sub.code] == true }) { withContext(reading) { fetch() } } }
        when {
            before == null || sub.lastRefreshMillis == null || sub.failed -> unreadOnes.withPermit { fetched() }
            sub.code in before -> largeOnes.withPermit { fetched() }
            else -> fetched()
        }
    }

    /** The feed of [sub] had [bytes]; 0 when none came, which says nothing of its size. */
    fun read(sub: Subscription, bytes: Int) {
        if (bytes > 0) read[sub.code] = bytes >= LARGE_FEED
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

/** A subscription as [SourceStats][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceStats] keeps it: its id says too much for a setting, and is longer. */
internal val Subscription.code: Int get() = creatorId.hashCode()

/**
 * Which of one source's channels answer in a round, after what the rounds before heard: whether the source was silent ([before]) and which channels
 * did not answer when last asked ([known], those that hang). It says in which order to ask and when to stop, since a call with no answer takes a whole timeout.
 *
 * No channel is left out for good, whatever the others do. To be asked moves a channel behind the others by age, answered or not, so a round that
 * asks by age gets the longest unasked closer to the front. Any other round asks all that are not known to hang, or stops since it found more that
 * hang, and those then wait behind the ones that do not.
 */
internal class SourceHearing(private val before: Silent?, private val known: Set<Int>, private val feeds: Boolean = false) {
    private val lock = newLock()
    private val missed = HashSet<Int>()
    private val answered = HashSet<Int>()
    private var inARow = 0
    private var most = SILENT_CALLS

    /** The first call in a row with no answer. */
    var silentFrom: Int = 0
        private set

    /** Whether so many calls in a row had no answer that what is left waits for the next round. */
    val enough: Boolean get() = lock.withLock { inARow >= most }

    fun hangs(sub: Subscription): Boolean = sub.code in known

    /**
     * [subs] in the order to ask them: as given, which is the most watched first with Smart updates, then those that hang, the longest unasked of them
     * first. After a silent round all of them, the longest unasked first.
     */
    fun order(subs: List<Subscription>, now: Long): List<Subscription> {
        // why: a time ahead of this device's clock would keep a channel at the back until the clock gets there
        val byAge = subs.sortedBy { sub -> sub.lastRefreshMillis?.takeIf { it <= now } ?: 0 }
        return if (before == null) subs.filterNot(::hangs) + byAge.filter(::hangs) else byAge
    }

    fun answered(sub: Subscription): Unit = lock.withLock {
        inARow = 0
        answered += sub.code
    }

    /** A call failed in another way than with no answer, which says nothing of who answers. */
    fun refused(): Unit = lock.withLock { inARow = 0 }

    /** [call], for [sub], had no answer. */
    fun missed(sub: Subscription, call: Int): Unit = lock.withLock {
        if (inARow++ == 0) silentFrom = call
        missed += sub.code
        most = when {
            feeds -> SILENT_FEEDS

            // why: after a silent round those that hang are asked among the others, so one of them must not end the round for those behind it
            if (before == null) hangs(sub) else before == Silent.SOURCE && answered.isEmpty() -> 1

            else -> SILENT_CALLS
        }
    }

    /** What the next round has to know of the source; [blamed]: the silence was the source's. */
    fun silent(blamed: Boolean): Silent? = lock.withLock {
        when {
            answered.isNotEmpty() -> null
            missed.all { it in known } -> before
            blamed -> Silent.SOURCE
            else -> before ?: Silent.UNSURE
        }
    }

    /** The channels known to hang after this round. */
    fun hanging(): Set<Int> = lock.withLock { known + missed - answered }
}
