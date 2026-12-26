package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.ktor.http.Url
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile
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

/** Calls an extension made and how many of them the server refused (429 or 503). */
public data class CallCount(val calls: Int = 0, val refusals: Int = 0) {
    public operator fun plus(o: CallCount): CallCount = CallCount(calls + o.calls, refusals + o.refusals)
}

// why: one origin for the default clock, so timestamps from different pacers compare
private val pacerOrigin = TimeSource.Monotonic.markNow()

// why: runtimes are opened per call, so the pace lives here, one pacer per (extension, host, route), for the app's lifetime
public class Pacers(private val now: () -> Long = { pacerOrigin.elapsedNow().inWholeMilliseconds }) {
    private val map = concurrentMap<Pair<String, String>, Pacer>()
    private val counts = concurrentMap<String, CallCount>()
    private val locks = concurrentMap<String, Mutex>()

    public fun of(extensionId: String, host: String, route: String? = null): Pacer = map.getOrCreate(extensionId to (route?.let { "$host via $it" } ?: host)) { Pacer(now) }

    // why: runtimes open per call, so the per-extension WebView lock lives here with the pace
    internal fun extensionLock(extensionId: String): Mutex = locks.getOrCreate(extensionId) { Mutex() }

    internal fun count(extensionId: String, refused: Boolean) {
        counts.mergeValue(extensionId, CallCount(1, if (refused) 1 else 0), CallCount::plus)
    }

    /** The calls counted for [extensionId] since the last drain; the count starts again from zero. */
    public fun drain(extensionId: String): CallCount = counts.remove(extensionId) ?: CallCount()

    /** The longest wait any of [extensionId]'s hosts would impose on a call now. */
    public fun blockedFor(extensionId: String): Long = map.entries.filter { it.key.first == extensionId }.maxOfOrNull { it.value.blockedFor() } ?: 0

    /** The widest gap Auto keeps between calls to one of [extensionId]'s hosts now; 0 = full speed. */
    public fun autoGap(extensionId: String): Long = map.entries.filter { it.key.first == extensionId }.maxOfOrNull { it.value.autoGap } ?: 0
}

private fun String.isRetryable(): Boolean = uppercase() in setOf("GET", "HEAD", "OPTIONS")

private fun HttpResponse.refused(): Boolean = status == 429 || status == 503

public class RateLimitedHttp(
    private val inner: HttpFetcher,
    private val extensionId: String,
    private val limit: RateLimit,
    private val pacers: Pacers,
    // why: a server limits the address that asks, so a source relayed through a peer (ADR 0007) keeps a pace of its own, not the one its direct 429s set
    private val route: suspend () -> String? = { null },
) : HttpFetcher {
    override suspend fun fetchWithoutRedirects(request: HttpRequest): HttpResponse {
        if (limit == RateLimit.Off) return inner.fetchWithoutRedirects(request).also { pacers.count(extensionId, it.refused()) }
        val host = Url(request.url).host.lowercase()
        val pacer = pacers.of(extensionId, host, route())
        var attempt = 0
        while (true) {
            pacer.acquire(limit, host)
            val res = inner.fetchWithoutRedirects(request)
            pacers.count(extensionId, res.refused())
            val wait = pacer.waitAskedBy(limit, res) ?: return res
            // why: only Auto retries, and only a short wait, so a call still fits the 30 s call timeout; only a safe method, since a POST may already have taken effect
            if (limit != RateLimit.Auto || !request.method.isRetryable() || attempt++ >= RETRIES || wait > MAX_RETRY_WAIT_MILLIS) return res
        }
    }
}
