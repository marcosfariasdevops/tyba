package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlin.io.encoding.Base64

/** A WireGuard client config with one server, reduced to what a userspace tunnel needs. */
public data class WireGuardConfig(
    val name: String,
    val privateKey: String,
    val addresses: List<String>,
    val dns: List<String>,
    val mtu: Int?,
    val peer: WireGuardPeer,
)

/** The server of a [WireGuardConfig]. */
public data class WireGuardPeer(
    val publicKey: String,
    val presharedKey: String?,
    val endpointHost: String,
    val endpointPort: Int,
    val allowedIps: List<String>,
    val keepalive: Int?,
)

/** Why a config file was refused. */
public enum class ConfigProblem { TOO_LARGE, NO_INTERFACE, NO_PRIVATE_KEY, BAD_KEY, NO_ADDRESS, NO_PEER, MORE_THAN_ONE_PEER, NO_ENDPOINT }

/** A config file that [parseWireGuardConfig] refused. */
public class WireGuardConfigException(public val problem: ConfigProblem) : IllegalArgumentException(problem.name)

private const val MAX_CONFIG_BYTES = 16 * 1024
private const val DEFAULT_KEEPALIVE = 25

/** The base64 text of a 32 byte key, with its padding. */
private const val KEY_LENGTH = 44

private fun validKey(text: String): Boolean = runCatching { Base64.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(text).size == 32 }.getOrDefault(false)

private fun Map<String, List<String>>.list(key: String): List<String> = this[key].orEmpty().flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }

/**
 * Reads a wg-quick style file with one peer. Keys the tunnel does not use (PostUp, PreDown, Table, SaveConfig, ListenPort and the rest)
 * are dropped, so a file can never run a command. Throws [WireGuardConfigException].
 */
public fun parseWireGuardConfig(name: String, text: String): WireGuardConfig {
    if (text.encodeToByteArray().size > MAX_CONFIG_BYTES) throw WireGuardConfigException(ConfigProblem.TOO_LARGE)
    var seenInterface = false
    var section: String? = null
    val iface = mutableMapOf<String, MutableList<String>>()
    val peers = mutableListOf<MutableMap<String, MutableList<String>>>()
    fun current() = when (section) {
        "interface" -> iface
        "peer" -> peers.last()
        else -> null
    }
    for (raw in text.lineSequence()) {
        val line = raw.substringBefore('#').substringBefore(';').trim()
        if (line.isEmpty()) continue
        if (line.startsWith("[") && line.endsWith("]")) {
            section = when (line.substring(1, line.length - 1).trim().lowercase()) {
                "interface" -> "interface".also { seenInterface = true }
                "peer" -> "peer".also { peers += mutableMapOf<String, MutableList<String>>() }
                else -> null
            }
            continue
        }
        val eq = line.indexOf('=')
        if (eq < 0) continue
        current()?.getOrPut(line.substring(0, eq).trim().lowercase()) { mutableListOf() }?.add(line.substring(eq + 1).trim())
    }
    if (!seenInterface) throw WireGuardConfigException(ConfigProblem.NO_INTERFACE)
    val privateKey = iface["privatekey"]?.firstOrNull()?.takeIf { it.isNotEmpty() } ?: throw WireGuardConfigException(ConfigProblem.NO_PRIVATE_KEY)
    if (!validKey(privateKey)) throw WireGuardConfigException(ConfigProblem.BAD_KEY)
    val addresses = iface.list("address").ifEmpty { throw WireGuardConfigException(ConfigProblem.NO_ADDRESS) }
    if (peers.isEmpty()) throw WireGuardConfigException(ConfigProblem.NO_PEER)
    if (peers.size > 1) throw WireGuardConfigException(ConfigProblem.MORE_THAN_ONE_PEER)
    val peer = peers.single()
    val publicKey = peer["publickey"]?.firstOrNull()?.takeIf(::validKey) ?: throw WireGuardConfigException(ConfigProblem.BAD_KEY)
    val preshared = peer["presharedkey"]?.firstOrNull()?.takeIf { it.isNotEmpty() }?.also { if (!validKey(it)) throw WireGuardConfigException(ConfigProblem.BAD_KEY) }
    val (host, port) = parseEndpoint(peer["endpoint"]?.firstOrNull()) ?: throw WireGuardConfigException(ConfigProblem.NO_ENDPOINT)
    return WireGuardConfig(
        name = name,
        privateKey = privateKey,
        addresses = addresses,
        // why: wg-quick allows search domains in DNS, which the tunnel's resolver cannot take
        dns = iface.list("dns").filter(::isIpLiteral),
        mtu = iface["mtu"]?.firstOrNull()?.toIntOrNull(),
        peer = WireGuardPeer(
            publicKey = publicKey,
            presharedKey = preshared,
            endpointHost = host,
            endpointPort = port,
            allowedIps = peer.list("allowedips").ifEmpty { listOf("0.0.0.0/0", "::/0") },
            keepalive = peer["persistentkeepalive"]?.firstOrNull()?.toIntOrNull() ?: DEFAULT_KEEPALIVE,
        ),
    )
}

private fun parseEndpoint(text: String?): Pair<String, Int>? {
    if (text.isNullOrBlank()) return null
    val (host, port) = hostPort(text.trim(), 0)
    return if (host.isNotBlank() && port in 1..65535) host to port else null
}

// why: validKey takes a key without its padding, and wireproxy refuses one with an error that quotes it, which Settings shows
private fun padded(key: String): String = key.padEnd(KEY_LENGTH, '=')

/**
 * The file wireproxy reads: the interface and peer of this config, the endpoint as the literal address [endpoint] (resolved by the app),
 * and a SOCKS5 listener on 127.0.0.1:[socksPort] that asks for [user] and [password].
 */
internal fun WireGuardConfig.wireproxyConfig(endpoint: String, socksPort: Int, user: String, password: String): String {
    val host = endpoint.substringBefore('%')
    val literal = if (':' in host) "[$host]" else host
    return buildString {
        appendLine("[Interface]")
        appendLine("PrivateKey = ${padded(privateKey)}")
        appendLine("Address = ${addresses.joinToString(", ")}")
        // why: a config without DNS still has to resolve names inside the tunnel, so it asks a public resolver through it
        appendLine("DNS = ${dns.ifEmpty { listOf("1.1.1.1") }.joinToString(", ")}")
        mtu?.let { appendLine("MTU = $it") }
        // why: wireproxy's /readyz answers 200 without a handshake unless it pings through the tunnel, so a dead tunnel looked up
        checkAlive()?.let {
            appendLine("CheckAlive = $it")
            appendLine("CheckAliveInterval = $CHECK_ALIVE_SECONDS")
        }
        appendLine()
        appendLine("[Peer]")
        appendLine("PublicKey = ${padded(peer.publicKey)}")
        peer.presharedKey?.let { appendLine("PresharedKey = ${padded(it)}") }
        appendLine("Endpoint = $literal:${peer.endpointPort}")
        appendLine("AllowedIPs = ${peer.allowedIps.joinToString(", ")}")
        peer.keepalive?.let { appendLine("PersistentKeepalive = $it") }
        appendLine()
        appendLine("[Socks5]")
        appendLine("BindAddress = 127.0.0.1:$socksPort")
        appendLine("Username = $user")
        appendLine("Password = $password")
        appendLine()
        // why: with an IPv6 interface address wireproxy dials a name's IPv6 address first, which hangs where the provider carries
        // no IPv6 inside the tunnel (Windscribe); IPv6 stays the fallback for a name without an IPv4 address
        appendLine("[Resolve]")
        appendLine("ResolveStrategy = ipv4")
    }
}

private const val CHECK_ALIVE_V4 = "1.1.1.1"
private const val CHECK_ALIVE_V6 = "2606:4700:4700::1111"

// why: wireproxy pings for as long as it runs, and only the start needs it: its default of 5 s wakes the radio for nothing, while the
// 25 s of the keepalive would leave one ping in the 15 s that a start waits, so a single lost packet would fail it
private const val CHECK_ALIVE_SECONDS = 10

private fun isIpv4Address(cidr: String): Boolean = ':' !in cidr.substringBefore('/')

// why: a split tunnel cannot reach a public resolver, so it keeps the old readiness rather than never coming up
private fun WireGuardConfig.checkAlive(): String? = when {
    addresses.any(::isIpv4Address) && "0.0.0.0/0" in peer.allowedIps -> CHECK_ALIVE_V4
    addresses.any { !isIpv4Address(it) } && "::/0" in peer.allowedIps -> CHECK_ALIVE_V6
    else -> null
}

/** True when [text] has an [Interface] and a [Peer] section header line, as a wg-quick config does; says nothing about the keys being valid. */
public fun looksLikeWireGuardConfig(text: String): Boolean {
    val headers = text.lineSequence().map { it.trim().lowercase().replace(Regex("\\s+"), "") }.toSet()
    return "[interface]" in headers && "[peer]" in headers
}

/** A file name for a config read from a QR code (#224): the peer's endpoint host plus ".conf", or "QR code.conf" when [text] does not parse. */
public fun qrServerName(text: String): String = runCatching { parseWireGuardConfig("", text).peer.endpointHost + ".conf" }.getOrDefault("QR code.conf")

/** A name for a server imported from [fileName]: the file name without ".conf", at most 64 characters, unique among [taken]. */
public fun serverName(fileName: String, taken: Collection<String>): String {
    val base = fileName.substringAfterLast('/').substringAfterLast('\\').removeSuffix(".conf").trim().take(64).ifEmpty { "WireGuard" }
    if (base !in taken) return base
    return generateSequence(2) { it + 1 }.map { "$base ($it)" }.first { it !in taken }
}
