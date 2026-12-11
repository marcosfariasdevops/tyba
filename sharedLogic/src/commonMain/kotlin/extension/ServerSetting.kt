package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.isIpLiteral
import java.net.InetAddress
import java.net.URI
import java.net.URISyntaxException

private val SINGLE_LABEL = Regex("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?")
private const val MAX_PORT = 65535
private const val HTTP_PORT = 80
private const val HTTPS_PORT = 443
private const val ULA_MASK = 0xfe
private const val ULA_PREFIX = 0xfc

/**
 * The canonical form of a `server` setting value (ADR 0003): lowercase scheme and host, default port dropped, no query, fragment or trailing slash.
 * Only http and https, no user info; the host is an IP literal, a DNS name or a single label. Throws [ExtensionRejected] otherwise.
 */
public fun normalizeServerUrl(input: String): String {
    val uri = try {
        URI(input.trim())
    } catch (e: URISyntaxException) {
        throw ExtensionRejected("bad server address", e)
    }
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") throw ExtensionRejected("bad server address")
    if (uri.userInfo != null) throw ExtensionRejected("bad server address")
    val host = uri.host?.lowercase() ?: throw ExtensionRejected("bad server address")
    val bare = host.removeSurrounding("[", "]")
    val valid = isIpLiteral(bare) || runCatching { requireDomain(bare) }.isSuccess || SINGLE_LABEL.matches(bare)
    if (!valid) throw ExtensionRejected("bad server address")
    val port = uri.port
    if (port != -1 && port !in 1..MAX_PORT) throw ExtensionRejected("bad server address")
    val shown = when {
        port == -1 || (scheme == "http" && port == HTTP_PORT) || (scheme == "https" && port == HTTPS_PORT) -> ""
        else -> ":$port"
    }
    val path = uri.rawPath.orEmpty().trimEnd('/')
    return "$scheme://$host$shown$path"
}

/** The host of a [normalizeServerUrl] result: lowercase, without IPv6 brackets (ADR 0003). */
internal fun serverHost(normalizedUrl: String): String = URI(normalizedUrl).host.lowercase().removeSurrounding("[", "]")

/**
 * Whether [host] is on a private network (ADR 0003): RFC 1918, loopback, link-local, `fc00::/7`, a single label, `localhost` or `.local`.
 * Never resolves a name; only IP literals are parsed.
 */
public fun isPrivateNetworkHost(host: String): Boolean {
    val h = host.lowercase().removeSurrounding("[", "]").trimEnd('.')
    if (!isIpLiteral(h)) return '.' !in h || h == "localhost" || h.endsWith(".local")
    val address = InetAddress.getByName(h)
    return address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress ||
        (address.address.size == 16 && (address.address[0].toInt() and ULA_MASK) == ULA_PREFIX)
}

/** Whether a `secret` sent to [serverUrl] would travel in clear over a public network: http to a host that is not private (ADR 0003). */
public fun sendsSecretInClear(serverUrl: String): Boolean = runCatching {
    val url = normalizeServerUrl(serverUrl)
    url.startsWith("http://") && !isPrivateNetworkHost(serverHost(url))
}.getOrDefault(false)

/** The hosts a manifest's `server` values allow: [domains] match like a grant (host and subdomains), [exact] only themselves (ADR 0003). */
internal data class ServerGrants(val domains: List<String>, val exact: List<String>)

/** The hosts [picked] `server` values grant to [m]. Empty unless the manifest takes user domains (ADR 0003). */
internal fun serverGrants(m: Manifest, picked: Map<String, String>): ServerGrants {
    if (!m.userDomains) return ServerGrants(emptyList(), emptyList())
    val hosts = m.settings.filter { it.type == SETTING_SERVER }.mapNotNull { s -> picked[s.key]?.let(::serverHost) }
    val (exact, domains) = hosts.partition { isIpLiteral(it) || ('.' !in it && it != "localhost") }
    return ServerGrants(domains.distinct(), exact.distinct())
}

/** [picked] with every `server` value normalised; a value that fails is dropped, and all of them when the manifest takes no user domains (ADR 0003). */
internal fun normalizedSettings(m: Manifest, picked: Map<String, String>): Map<String, String> {
    val servers = m.settings.filter { it.type == SETTING_SERVER }.map { it.key }.toSet()
    return picked.mapNotNull { (k, v) ->
        when {
            k !in servers -> k to v
            !m.userDomains -> null
            else -> runCatching { normalizeServerUrl(v) }.getOrNull()?.let { k to it }
        }
    }.toMap()
}
