package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.parseAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.urlDecode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.urlEncode

/** Default TCP port for an open watch session. */
public const val WATCH_PORT: Int = 47111

/** Validity of an unused invite, measured by the host. */
public const val INVITE_TTL_MILLIS: Long = 10 * 60 * 1_000L

private const val INVITE_PREFIX = "tyba://watch?"
private val fingerprintPattern = Regex("[0-9a-f]{64}")

// why: a 16-byte token has 21 full base64url digits and one digit with four zero padding bits
private val tokenPattern = Regex("[A-Za-z0-9_-]{21}[AQgw]")

/** A one-time invitation pinned to the public key of the host's current session. */
public data class WatchInvite(
    val fingerprint: String,
    val token: String,
    val expiresAtMillis: Long,
    val hostName: String,
    val addresses: List<String>,
) {
    /** Encodes an invitation for sharing as a link or QR code. */
    public fun encode(): String = INVITE_PREFIX + (
        listOf("f" to fingerprint, "t" to token, "e" to expiresAtMillis.toString(), "n" to hostName) + addresses.map { "a" to it }
        ).joinToString("&") { (key, value) -> "$key=${urlEncode(value)}" }

    public companion object {
        /** Reads an invite link with at least one usable address. */
        public fun parse(text: String): WatchInvite? {
            val link = text.trim()
            if (!link.startsWith(INVITE_PREFIX)) return null
            val params = link.removePrefix(INVITE_PREFIX).split('&').mapNotNull { param ->
                val key = param.substringBefore('=', "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                runCatching { key to urlDecode(param.substringAfter('=')) }.getOrNull()
            }.groupBy({ it.first }, { it.second })
            val fingerprint = params["f"]?.singleOrNull()?.takeIf(fingerprintPattern::matches) ?: return null
            val token = params["t"]?.singleOrNull()?.takeIf(tokenPattern::matches) ?: return null
            val expires = params["e"]?.singleOrNull()?.toLongOrNull() ?: return null
            val name = params["n"]?.singleOrNull() ?: return null
            val addresses = params["a"].orEmpty().filter { watchAddress(it) != null }
            return WatchInvite(fingerprint, token, expires, name, addresses).takeIf { addresses.isNotEmpty() }
        }
    }
}

internal fun watchAddress(text: String): PeerAddress? = parseAddress(text, WATCH_PORT)?.takeIf {
    it.hostString.none { char -> char in "/?#@[]" || char.isISOControl() }
}
