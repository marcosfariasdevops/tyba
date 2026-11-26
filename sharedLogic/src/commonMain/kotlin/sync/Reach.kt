package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import java.net.URLDecoder
import java.net.URLEncoder

/** What a test connection to an address found. */
public enum class Reach {
    /** A tyba device answered; [Probe.deviceId] says which. */
    REACHABLE,

    /** The address leads back to this device. */
    THIS_DEVICE,

    /** The host answered but nothing listens on that port: tyba is closed there, sync is off, or it uses another port. */
    REFUSED,

    /** No answer in time: a firewall or VPN drops the packets, or the host is off. */
    TIMED_OUT,

    /** This device has no route there: often a VPN kill switch, or another network. */
    NO_ROUTE,
    UNKNOWN_HOST,

    /** Something answered on that port, but not tyba. */
    NOT_TYBA,
    INVALID,
}

/** The outcome of [SyncService.probe]; [millis] is how long the connection took. */
public data class Probe(val address: String, val reach: Reach, val millis: Long? = null, val deviceId: String? = null)

/** Where a known address of a paired device came from. */
public enum class AddressSource { MANUAL, FOUND, LAST }

public data class KnownAddress(val address: String, val source: AddressSource)

private const val PAIR_LINK_PREFIX = "tyba://pair?"

/**
 * What a pairing QR code carries: the device's id (its certificate fingerprint), name and addresses.
 * The device that scans it dials those addresses and pairs only with the device of that id (ADR 0030).
 */
public data class PairLink(val deviceId: String, val name: String, val addresses: List<String>) {
    public fun encode(): String =
        PAIR_LINK_PREFIX + (listOf("id" to deviceId, "n" to name) + addresses.map { "a" to it }).joinToString("&") { (k, v) -> "$k=${enc(v)}" }

    public companion object {
        /** A link from [encode]; null for anything else, so the address field can take either. */
        public fun parse(text: String): PairLink? {
            val t = text.trim()
            if (!t.startsWith(PAIR_LINK_PREFIX)) return null
            val params = t.removePrefix(PAIR_LINK_PREFIX).split('&').mapNotNull { p ->
                val k = p.substringBefore('=', "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                runCatching { k to URLDecoder.decode(p.substringAfter('='), "UTF-8") }.getOrNull()
            }
            val id = params.firstOrNull { it.first == "id" }?.second?.takeIf { it.isNotBlank() } ?: return null
            val addresses = params.filter { it.first == "a" }.map { it.second }.filter { parseAddress(it) != null }
            if (addresses.isEmpty()) return null
            return PairLink(id, params.firstOrNull { it.first == "n" }?.second.orEmpty(), addresses)
        }
    }
}

// why: the Charset overloads need Android 13 (API 33), and minSdk is 26
private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
