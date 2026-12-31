package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyAuthException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException
import kotlin.time.Duration

/** What the user can do about a source failure, including its wrapped causes. */
public enum class SourceErrorKind { VERIFY, SIGN_IN, ALLOWLIST, RATE_LIMIT, TUNNEL_DOWN, PROXY_AUTH, WEBVIEW_UNAVAILABLE, ACCOUNT, NOT_CHOSEN, OTHER }

/** A failure of a [BuiltInSources] that says by itself what the person or the app can do about it. */
public interface BuiltInFailure {
    /** [SourceErrorKind.isSetUp] kinds are a set-up this device lacks, not something that went wrong. */
    public val kind: SourceErrorKind get() = SourceErrorKind.OTHER

    /** How long the source asks to be left alone; null when it does not. */
    public val pause: Duration? get() = null

    /** Whether the source said nothing in time, and not that something is wrong. */
    public val noAnswer: Boolean get() = false
}

/** Whether this is something this device has yet to set up, which another of the person's devices may have: it is never stored, since what is stored syncs. */
public val SourceErrorKind.isSetUp: Boolean get() = this == SourceErrorKind.ACCOUNT || this == SourceErrorKind.NOT_CHOSEN

/** Whether [error] says that this device lacks a set-up, and not that something went wrong. */
internal fun lacksSetUp(error: Throwable?): Boolean = (error as? BuiltInFailure)?.kind?.isSetUp == true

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
