package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyAuthException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException
import kotlin.time.Duration

/** What the user can do about a source failure, including its wrapped causes. */
public enum class SourceErrorKind { VERIFY, SIGN_IN, ALLOWLIST, RATE_LIMIT, TUNNEL_DOWN, PROXY_AUTH, WEBVIEW_UNAVAILABLE, ACCOUNT, NOT_CHOSEN, OTHER }

/** A failure of a [BuiltInSources] that says by itself what the person or the app can do about it. */
public interface BuiltInFailure {
    /** [SourceErrorKind.ACCOUNT] and [SourceErrorKind.NOT_CHOSEN] are a set-up this device lacks, not something that went wrong. */
    public val kind: SourceErrorKind get() = SourceErrorKind.OTHER

    /** How long the source asks to be left alone; null when it does not. */
    public val pause: Duration? get() = null
}

private const val SETUP_PREFIX = "source-setup@"

/** What is missing on this device for the source of [error] to answer; null for a real failure. */
internal fun missingSetup(error: Throwable?): SourceErrorKind? = (error as? BuiltInFailure)?.kind?.takeIf { it != SourceErrorKind.OTHER }

/** What a failed refresh stores as its subscription's `lastError`: the text of the failure, or which set-up is missing ([setupMissing]). */
internal fun Throwable.storedError(): String = missingSetup(this)?.let { SETUP_PREFIX + it.name } ?: errorText()

/** What is missing on this device for [this], a stored `lastError`; null for a failure. */
public fun String.setupMissing(): SourceErrorKind? = removePrefix(SETUP_PREFIX).takeIf { startsWith(SETUP_PREFIX) }?.let { name -> SourceErrorKind.entries.firstOrNull { it.name == name } }

private fun rejectedKind(message: String?): SourceErrorKind {
    val text = message.orEmpty().lowercase()
    return when {
        "no webview engine" in text || "does not declare webview capability" in text -> SourceErrorKind.WEBVIEW_UNAVAILABLE

        "rate limit" in text || "rate-limit" in text -> SourceErrorKind.RATE_LIMIT

        "host not in manifest domains" in text ||
            "not in manifest domains" in text ||
            "not allowed" in text ||
            "bad url:" in text ||
            "bad server address" in text ||
            "too many redirects" in text -> SourceErrorKind.ALLOWLIST

        else -> SourceErrorKind.OTHER
    }
}

/** Classifies [error], walking wrapped causes (up to 16 levels) so transport and policy failures keep their type through wrappers. */
public fun diagnoseSourceError(error: Throwable): SourceErrorKind {
    var current: Throwable? = error
    repeat(16) {
        val t = current ?: return SourceErrorKind.OTHER
        when (t) {
            is BuiltInFailure -> return t.kind
            is ExtensionChallengeException -> return if (t.kind == ChallengeKind.VERIFY) SourceErrorKind.VERIFY else SourceErrorKind.SIGN_IN
            is TunnelDownException -> return SourceErrorKind.TUNNEL_DOWN
            is ProxyAuthException -> return SourceErrorKind.PROXY_AUTH
            is ExtensionRejected -> rejectedKind(t.message).takeIf { it != SourceErrorKind.OTHER }?.let { return it }
        }
        val next = t.cause
        if (next === t) return SourceErrorKind.OTHER
        current = next
    }
    return SourceErrorKind.OTHER
}
