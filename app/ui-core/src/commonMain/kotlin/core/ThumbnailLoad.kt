package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.staticCompositionLocalOf
import coil3.network.HttpException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramRefusal
import kotlinx.coroutines.sync.Semaphore

enum class LoadFailure { TRANSIENT, PERMANENT, REFUSED }

/** 429/503: the host refuses; 400/403/404/410 and an empty or undecodable body (DeArrow's 204): this URL will not load; anything else (timeouts, offline, 5xx): try again. */
fun classify(httpCode: Int?, decodeFailed: Boolean): LoadFailure = when {
    httpCode == 429 || httpCode == 503 -> LoadFailure.REFUSED
    httpCode == 400 || httpCode == 403 || httpCode == 404 || httpCode == 410 -> LoadFailure.PERMANENT
    decodeFailed -> LoadFailure.PERMANENT
    else -> LoadFailure.TRANSIENT
}

// why: Coil reports an empty body or an unreadable image as an IllegalStateException (no decoder, no body), never as an HTTP code
fun classify(t: Throwable?): LoadFailure = when {
    t is HttpException -> classify(t.response.code, false)
    t is TelegramException && t.refusal is TelegramRefusal.TooMany -> LoadFailure.REFUSED
    else -> classify(null, t is IllegalStateException)
}

val RETRY_DELAYS_MILLIS: List<Long> = listOf(2_000, 8_000, 30_000)

/** Which candidate loads now and what to do after a failure. Immutable; each call returns the next state. */
data class ThumbnailAttempt(val candidates: List<String>, val index: Int = 0, val retries: Int = 0, val autoStopped: Boolean = false) {
    val url: String? get() = candidates.getOrNull(index)
    val exhausted: Boolean get() = index >= candidates.size

    /** PERMANENT: next candidate, retries reset. REFUSED: stays, autoStopped. TRANSIENT: stays; autoStopped once every delay of [RETRY_DELAYS_MILLIS] has been used. */
    fun failed(f: LoadFailure): ThumbnailAttempt = when (f) {
        LoadFailure.PERMANENT -> copy(index = index + 1, retries = 0, autoStopped = false)
        LoadFailure.REFUSED -> copy(autoStopped = true)
        LoadFailure.TRANSIENT -> (retries + 1).let { copy(retries = it, autoStopped = it > RETRY_DELAYS_MILLIS.size) }
    }

    /** The wait before the next automatic retry, or null when none is due (autoStopped, exhausted, or the next candidate loads at once). */
    fun retryDelay(): Long? = if (autoStopped || exhausted) null else RETRY_DELAYS_MILLIS.getOrNull(retries - 1)

    /** A tap: retry at once and allow automatic retries again; when exhausted, start over from the first candidate. */
    fun tapped(): ThumbnailAttempt = if (exhausted) ThumbnailAttempt(candidates) else copy(retries = 0, autoStopped = false)
}

/** At most 2 automatic image retries in flight in the whole app (grill #213 Q2). */
object ImageRetryLimit {
    val permits = Semaphore(2)
}

/** Whether automatic retries for [source]'s images must wait; the app's asks the network policy, tests and previews always allow. */
fun interface RetryPolicy {
    suspend fun spared(source: String?): Boolean
}

val LocalRetryPolicy = staticCompositionLocalOf { RetryPolicy { false } }
