package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.ktor.http.Url
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.TimeSource

public sealed interface RateLimit {
    public data object Auto : RateLimit
    public data object Off : RateLimit
    public data class Fixed(val perMinute: Int) : RateLimit

    public fun encode(): String = when (this) {
        Auto -> "auto"
        Off -> "off"
        is Fixed -> perMinute.toString()
    }

    public companion object {
        public fun parse(s: String?): RateLimit = when (s) {
            null, "auto" -> Auto
            "off" -> Off
            else -> s.toIntOrNull()?.takeIf { it > 0 }?.let(::Fixed) ?: Auto
        }
    }
}

private const val MAX_GAP_MILLIS = 60_000L
private const val MIN_BACKOFF_MILLIS = 500L
private const val SPEED_UP_AFTER_SUCCESSES = 10
private const val MAX_RETRY_WAIT_MILLIS = 10_000L
private const val RETRIES = 2
private const val GATEWAY_RETRY_MILLIS = 1_000L
private const val GATEWAY_RETRY_WINDOW_MILLIS = 5000L
private const val COUNTS_EVERY_MILLIS = 1_000L

// why: in Auto the server sets the pace: a refusal doubles the gap between call starts, ten successes in a row shrink it by a quarter
public class Pacer(private val now: () -> Long) {
    private val lock = Mutex()

    @Volatile private var nextAt = 0L

    @Volatile internal var autoGap = 0L
        private set
    private var streak = 0

    internal fun blockedFor(): Long = (nextAt - now()).coerceAtLeast(0)

    internal suspend fun acquire(limit: RateLimit, host: String) {
        val spacing = if (limit is RateLimit.Fixed) 60_000L / limit.perMinute else autoGap
        val wait = lock.withLock {
            val t = maxOf(now(), nextAt)
            // why: a wait past the call timeout would only end as "timed out", so refuse without taking a slot
            if (t - now() <= CALL_TIMEOUT_MILLIS) nextAt = t + spacing
            t - now()
        }
        if (wait > CALL_TIMEOUT_MILLIS) throw ExtensionRejected("rate limited by $host; try again in ${((wait + 59_999) / 60_000).coerceAtLeast(1)} min")
        if (wait > 0) delay(wait)
    }

    internal suspend fun waitAskedBy(limit: RateLimit, res: HttpResponse): Long? = lock.withLock {
        val refused = res.refused()
        if (!refused) {
            if (limit == RateLimit.Auto && res.status < 400 && autoGap > 0 && ++streak >= SPEED_UP_AFTER_SUCCESSES) {
                streak = 0
                autoGap = (autoGap * 3 / 4).takeIf { it >= 50 } ?: 0
            }
            return@withLock null
        }
        streak = 0
        val asked = res.headers["retry-after"]?.trim()?.toLongOrNull()?.coerceIn(0, 86_400)?.times(1000)
        if (limit == RateLimit.Auto) autoGap = maxOf(autoGap * 2, MIN_BACKOFF_MILLIS, asked ?: 0).coerceAtMost(MAX_GAP_MILLIS)
        val wait = asked ?: autoGap
        nextAt = maxOf(nextAt, now() + wait)
        wait
    }
}

/** A server and the path asked of it, its changing parts read "…" ([addressOf]). */
public data class Address(val host: String, val path: String)

/** The most addresses one count keeps apart; calls to any further one share [OtherAddresses]. */
internal const val MAX_ADDRESSES = 40

private const val HIDDEN = "…"
private const val MAX_SEGMENTS = 5

// why: a host no URL has, so what is over the cap never adds to a real address
private val OtherAddresses = Address(HIDDEN, "/$HIDDEN")

// why: a segment with a digit, a sign or many letters is most likely an id or a key, which must not be kept
private val PLAIN_SEGMENT = Regex("v\\d{1,2}|[A-Za-z_.\\-]{1,24}")

/** The words after which a path names what is asked for, such as a channel or a search. */
private val NAMING_SEGMENTS = setOf("artist", "artists", "c", "channel", "channels", "comic", "manga", "playlist", "profile", "r", "search", "series", "tag", "tags", "title", "u", "user", "users", "video", "videos", "watch")

/** The address of [url] to count its call under: nothing after "?" and no part of the path that looks like it names one thing. */
internal fun addressOf(url: String): Address {
    val parsed = Url(url)
    val segments = parsed.encodedPath.split('/').filter { it.isNotEmpty() }
    // why: everything after a naming word may be part of the name
    val named = segments.indexOfFirst { it.lowercase() in NAMING_SEGMENTS }.takeIf { it >= 0 } ?: segments.size
    val kept = segments.take(MAX_SEGMENTS).mapIndexed { i, segment -> if (i > named || !PLAIN_SEGMENT.matches(segment)) HIDDEN else segment }
    val path = kept.filterIndexed { i, segment -> segment != HIDDEN || kept.getOrNull(i - 1) != HIDDEN }
    return Address(parsed.host.lowercase(), path.joinToString("/", prefix = "/"))
}

/**
 * Calls an extension made: how many the server refused (429 or 503), how many failed (no answer, or a server error) and how long the
 * answered ones took together, and the same for each address they went to.
 */
public data class CallCount(
    val calls: Int = 0,
    val refusals: Int = 0,
    val failures: Int = 0,
    val answerMillis: Long = 0,
    val addresses: Map<Address, CallCount> = emptyMap(),
) {
    public operator fun plus(o: CallCount): CallCount = CallCount(calls + o.calls, refusals + o.refusals, failures + o.failures, answerMillis + o.answerMillis, merged(o.addresses))

    private fun merged(other: Map<Address, CallCount>): Map<Address, CallCount> {
        if (other.isEmpty()) return addresses
        val sum = LinkedHashMap(addresses)
        other.forEach { (address, count) ->
            val key = if (address in sum || sum.keys.count { it != OtherAddresses } < MAX_ADDRESSES) address else OtherAddresses
            sum[key] = sum[key]?.plus(count) ?: count
        }
        return sum
    }

    /** How long an answer took on average; null when none came. */
    public val typicalAnswerMillis: Long? get() = (calls - failures).takeIf { it > 0 }?.let { answerMillis / it }
}

// why: one origin for the default clock, so timestamps from different pacers compare
private val pacerOrigin = TimeSource.Monotonic.markNow()

// why: runtimes are opened per call, so the pace lives here, one pacer per (extension, host, route), for the app's lifetime
public class Pacers(internal val now: () -> Long = { pacerOrigin.elapsedNow().inWholeMilliseconds }) {
    private val map = concurrentMap<Pair<String, String>, Pacer>()
    private val counts = concurrentMap<String, CallCount>()
    private val locks = concurrentMap<String, Mutex>()
    private val challenges = concurrentMap<String, Pair<ChallengeKind, String?>>()
    private val countMoves = MutableStateFlow(0L)
    private val challengeMoves = MutableStateFlow(0L)

    /** Moves at once when a challenge does and at most once a second when a count does, so a screen knows to read them again. */
    // why: a refresh counts dozens of calls a second, and each move makes a screen work out every source again (#2313); a state flow holds the last move through the delay
    public val changes: Flow<Long> = combine(
        countMoves.transform {
            emit(it)
            delay(COUNTS_EVERY_MILLIS)
        },
        challengeMoves,
        Long::plus,
    )

    public fun of(extensionId: String, host: String, route: String? = null): Pacer = map.getOrCreate(extensionId to (route?.let { "$host via $it" } ?: host)) { Pacer(now) }

    // why: runtimes open per call, so the per-extension WebView lock lives here with the pace
    internal fun extensionLock(extensionId: String): Mutex = locks.getOrCreate(extensionId) { Mutex() }

    internal fun count(extensionId: String, call: CallCount) {
        counts.mergeValue(extensionId, call, CallCount::plus)
        countMoves.update { it + 1 }
    }

    /** What [extensionId]'s server asks the person to do in a browser before it answers again; null when nothing. */
    public fun challenge(extensionId: String): ChallengeKind? = challenges[extensionId]?.first

    /** The page that asked for it, where the browser should open; null when unknown. */
    public fun challengeUrl(extensionId: String): String? = challenges[extensionId]?.second

    /** Notes that [extensionId] was asked for a check or a sign-in, or with a null [kind] that it answers again. */
    public fun challenged(extensionId: String, kind: ChallengeKind?, url: String? = null) {
        val asked = kind?.let { it to url }
        if (asked == challenges[extensionId]) return
        if (asked == null) challenges.remove(extensionId) else challenges[extensionId] = asked
        challengeMoves.update { it + 1 }
    }

    /** The calls counted for [extensionId] since the last drain, without starting the count again. */
    public fun pending(extensionId: String): CallCount = counts[extensionId] ?: CallCount()

    /** The extensions with calls counted since the last drain. */
    public fun counted(): Set<String> = counts.keys.toSet()

    /** The calls counted for [extensionId] since the last drain; the count starts again from zero. */
    public fun drain(extensionId: String): CallCount = counts.remove(extensionId) ?: CallCount()

    /** The longest wait any of [extensionId]'s hosts would impose on a call now. */
    public fun blockedFor(extensionId: String): Long = map.entries.filter { it.key.first == extensionId }.maxOfOrNull { it.value.blockedFor() } ?: 0

    /** The widest gap Auto keeps between calls to one of [extensionId]'s hosts now; 0 = full speed. */
    public fun autoGap(extensionId: String): Long = map.entries.filter { it.key.first == extensionId }.maxOfOrNull { it.value.autoGap } ?: 0
}

private fun String.isRetryable(): Boolean = uppercase() in setOf("GET", "HEAD", "OPTIONS")

private fun HttpResponse.refused(): Boolean = status == 429 || status == 503

private fun HttpResponse.gatewayFailed(): Boolean = status == 502 || status == 504

public class RateLimitedHttp(
    private val inner: HttpFetcher,
    private val extensionId: String,
    private val limit: RateLimit,
    private val pacers: Pacers,
    // why: a server limits the address that asks, so a source relayed through a peer (ADR 0007) keeps a pace of its own, not the one its direct 429s set
    private val route: suspend () -> String? = { null },
) : HttpFetcher {
    override suspend fun fetchWithoutRedirects(request: HttpRequest): HttpResponse {
        if (limit == RateLimit.Off) return counted(request)
        val host = Url(request.url).host.lowercase()
        val pacer = pacers.of(extensionId, host, route())
        var attempt = 0
        var started: Long? = null
        while (true) {
            pacer.acquire(limit, host)
            val first = started ?: pacers.now().also { started = it }
            val res = counted(request)
            val wait = pacer.waitAskedBy(limit, res)
            if (wait == null && !res.gatewayFailed()) return res
            // why: only Auto retries, and only a short wait, so a call still fits the 30 s call timeout; only a safe method, since a POST may already have taken effect
            if (limit != RateLimit.Auto || !request.method.isRetryable() || attempt++ >= RETRIES || (wait ?: 0) > MAX_RETRY_WAIT_MILLIS) return res
            // why: every try runs inside the one call timeout, so a gateway slow to fail goes back while the script has time for another server
            if (wait == null && pacers.now() - first > GATEWAY_RETRY_WINDOW_MILLIS) return res
            // why: a gateway error is no refusal, so the pace of other calls holds and only this one waits
            if (wait == null) delay(GATEWAY_RETRY_MILLIS * attempt)
        }
    }

    private suspend fun counted(request: HttpRequest): HttpResponse {
        val start = pacers.now()
        val res = runCatchingExceptions { inner.fetchWithoutRedirects(request) }
            .onFailure { count(request, CallCount(calls = 1, failures = 1)) }
            .getOrThrow()
        val refused = res.refused()
        val failed = !refused && res.status >= 500
        count(request, CallCount(1, if (refused) 1 else 0, if (failed) 1 else 0, if (failed) 0 else pacers.now() - start))
        return res
    }

    private fun count(request: HttpRequest, call: CallCount) {
        // why: a URL that does not parse is still a call, only of no address
        val address = runCatchingExceptions { addressOf(request.url) }.getOrNull()
        pacers.count(extensionId, if (address == null) call else call.copy(addresses = mapOf(address to call)))
    }
}
