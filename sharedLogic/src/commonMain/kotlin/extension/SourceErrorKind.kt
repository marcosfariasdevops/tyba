package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyAuthException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException

/** What the user can do about a source failure, including its wrapped causes. */
public enum class SourceErrorKind { VERIFY, SIGN_IN, ALLOWLIST, RATE_LIMIT, TUNNEL_DOWN, PROXY_AUTH, WEBVIEW_UNAVAILABLE, OTHER }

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
