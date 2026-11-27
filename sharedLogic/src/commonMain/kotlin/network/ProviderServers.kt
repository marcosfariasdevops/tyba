package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.random.Random

/** Mullvad's public WireGuard relay list. */
public const val MULLVAD_RELAYS_URL: String = "https://api.mullvad.net/public/relays/wireguard/v2"

/** The port every Mullvad WireGuard relay listens on. */
public const val MULLVAD_PORT: Int = 51820

/** Mullvad's in-tunnel DNS server. */
public const val MULLVAD_DNS: String = "10.64.0.1"

/** Windscribe's list; the path ends in the current Unix time in seconds, a cache breaker. */
public fun windscribeServersUrl(nowMillis: Long): String = "https://assets.windscribe.com/serverlist/mob-v2/1/${nowMillis / 1000}"

/**
 * One WireGuard server of a provider. [hostname] is the unique id (the current server is stored by it); [countryCode] is a lowercase
 * ISO code; [publicKey] is base64; [premium] is a Windscribe premium_only region; [inCountry] is Mullvad's include_in_country.
 */
@Serializable
public data class ProviderServer(
    val hostname: String,
    val countryCode: String,
    val country: String,
    val city: String,
    val publicKey: String,
    val ipv4: String,
    val ipv6: String? = null,
    val premium: Boolean = false,
    val inCountry: Boolean = true,
)

/** Which servers to use: a lowercase country code, and a city only with a country. */
@Serializable
public data class ServerFilter(val country: String? = null, val city: String? = null)

/** A country with its distinct sorted [cities]. */
public data class ProviderCountry(val code: String, val name: String, val cities: List<String>)

/** The server list is not the expected JSON. */
public class ServerListException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

private fun JsonElement?.obj(): JsonObject? = this as? JsonObject

private fun JsonElement?.arr(): JsonArray? = this as? JsonArray

private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.content?.takeIf { it != "null" }

// why: providers send flags as booleans or as 0/1 numbers.
private fun JsonElement?.flag(): Boolean? =
    when (text()?.lowercase()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> null
    }

private fun parseRoot(json: String): JsonObject =
    try {
        lenientJson.parseToJsonElement(json) as? JsonObject ?: throw ServerListException("Server list is not a JSON object")
    } catch (e: ServerListException) {
        throw e
    } catch (e: Exception) {
        throw ServerListException("Server list is not valid JSON", e)
    }

/** Parses the Mullvad relay list into servers; throws [ServerListException] on an unexpected shape. */
public fun parseMullvadRelays(json: String): List<ProviderServer> {
    val root = parseRoot(json)
    val locations = root["locations"].obj() ?: throw ServerListException("Mullvad list has no locations")
    val relays = root["wireguard"].obj()?.get("relays").arr() ?: throw ServerListException("Mullvad list has no wireguard relays")
    return relays
        .mapNotNull { it.obj() }
        .mapNotNull { relay ->
            val hostname = relay["hostname"].text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val ipv4 = relay["ipv4_addr_in"].text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val key = relay["public_key"].text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (relay["active"].flag() != true) return@mapNotNull null
            val location = relay["location"].text().orEmpty()
            val code = location.substringBefore('-').lowercase()
            val info = locations[location].obj()
            ProviderServer(
                hostname = hostname,
                countryCode = code,
                country = info?.get("country").text() ?: code,
                city = info?.get("city").text() ?: code,
                publicKey = key,
                ipv4 = ipv4,
                ipv6 = relay["ipv6_addr_in"].text()?.takeIf { it.isNotBlank() },
                premium = false,
                inCountry = relay["include_in_country"].flag() ?: true,
            )
        }.distinctBy { it.hostname }
}

/** Parses the Windscribe server list into servers; throws [ServerListException] on an unexpected shape. */
public fun parseWindscribeServers(json: String): List<ProviderServer> {
    val root = parseRoot(json)
    val regions = root["data"].arr() ?: throw ServerListException("Windscribe list has no data")
    return regions
        .mapNotNull { it.obj() }
        .flatMap { region ->
            val code = region["country_code"].text().orEmpty().lowercase()
            val country = region["name"].text() ?: code
            val premium = region["premium_only"].flag() ?: false
            region["groups"].arr().orEmpty().mapNotNull { it.obj() }.flatMap { group ->
                val key = group["wg_pubkey"].text()?.takeIf { it.isNotBlank() }
                val city = group["city"].text() ?: country
                if (key == null) {
                    emptyList()
                } else {
                    group["nodes"].arr().orEmpty().mapNotNull { it.obj() }.mapNotNull { node ->
                        val hostname = node["hostname"].text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val ip = node["ip3"].text()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        ProviderServer(hostname, code, country, city, key, ip, premium = premium)
                    }
                }
            }
        }.distinctBy { it.hostname }
}

/** Servers allowed by [filter] (and not premium when [freeOnly]), in list order. */
public fun List<ProviderServer>.matching(filter: ServerFilter, freeOnly: Boolean = false): List<ProviderServer> =
    filter {
        (!freeOnly || !it.premium) &&
            (
                filter.country == null ||
                    (
                        it.countryCode == filter.country &&
                            (if (filter.city != null) it.city == filter.city else it.inCountry)
                        )
                )
    }

/** Countries of the list, sorted by name, each with its distinct sorted cities. */
public fun List<ProviderServer>.countries(): List<ProviderCountry> =
    groupBy { it.countryCode }
        .map { (code, servers) -> ProviderCountry(code, servers.first().country, servers.map { it.city }.distinct().sorted()) }
        .sortedBy { it.name }

/** The server named [hostname], else the first, else null. */
public fun List<ProviderServer>.current(hostname: String): ProviderServer? = firstOrNull { it.hostname == hostname } ?: firstOrNull()

/** The server after [hostname], wrapping; the first when [hostname] is not in the list; null when empty. */
public fun List<ProviderServer>.next(hostname: String): ProviderServer? {
    if (isEmpty()) return null
    val i = indexOfFirst { it.hostname == hostname }
    return if (i < 0) first() else this[(i + 1) % size]
}

/** A random server other than [hostname], or any random one when none differs; null when empty. */
public fun List<ProviderServer>.randomOther(hostname: String, random: Random = Random.Default): ProviderServer? {
    if (isEmpty()) return null
    val others = filter { it.hostname != hostname }
    return (others.ifEmpty { this }).random(random)
}
