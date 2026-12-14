package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.stringPref
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okio.IOException

/** Where the tunnel's servers come from: imported config files, or the relay list of a provider account. */
public enum class TunnelSource { FILES, PROVIDER }

/** The stored relay list of the provider account and when it was fetched. */
@Serializable
public data class ProviderRelays(val fetchedAtMillis: Long = 0, val servers: List<ProviderServer> = emptyList())

// why: these hold keys and the account number, so they are device-only and no backup or sync carries them (ADR 0009)
public val TunnelSourcePref: Pref<TunnelSource> = enumPref("device.net.tunnel.source", PrefScope.DEVICE, TunnelSource.FILES)
public val TunnelProviderPref: Pref<ProviderAccount?> = Pref(
    "device.net.tunnel.provider",
    PrefScope.DEVICE,
    null,
    { a -> a?.let { lenientJson.encodeToString<ProviderAccount>(it) }.orEmpty() },
) { runCatching { lenientJson.decodeFromString<ProviderAccount>(it) }.getOrNull() }
public val TunnelRelaysPref: Pref<ProviderRelays> = Pref(
    "device.net.tunnel.relays",
    PrefScope.DEVICE,
    ProviderRelays(),
    { lenientJson.encodeToString(it) },
) { runCatching { lenientJson.decodeFromString<ProviderRelays>(it) }.getOrNull() }
public val TunnelFilterPref: Pref<ServerFilter> = Pref(
    "device.net.tunnel.filter",
    PrefScope.DEVICE,
    ServerFilter(),
    { lenientJson.encodeToString(it) },
) { runCatching { lenientJson.decodeFromString<ServerFilter>(it) }.getOrNull() }
public val TunnelFreeOnlyPref: Pref<Boolean> = boolPref("device.net.tunnel.free", PrefScope.DEVICE, false)
public val TunnelProviderCurrentPref: Pref<String> = stringPref("device.net.tunnel.provider.current", PrefScope.DEVICE)
public val TunnelRotateVideoPref: Pref<Boolean> = boolPref("device.net.tunnel.rotate.video", PrefScope.DEVICE, false)
public val TunnelRotateMinutesPref: Pref<Int> =
    Pref("device.net.tunnel.rotate.minutes", PrefScope.DEVICE, 0, Int::toString) { it.toIntOrNull()?.takeIf { m -> m >= 0 } }
public val TunnelRotateStartPref: Pref<Boolean> = boolPref("device.net.tunnel.rotate.start", PrefScope.DEVICE, false)

private const val KEEPALIVE_SECONDS = 25
private val ALL_TRAFFIC = listOf("0.0.0.0/0", "::/0")

/** The config for [server] with this account's keys; endpoints are IP literals, so no lookup is needed (ADR 0009). */
public fun ProviderAccount.config(server: ProviderServer): WireGuardConfig = when (this) {
    is MullvadAccount -> WireGuardConfig(
        name = server.hostname,
        privateKey = privateKey,
        addresses = listOfNotNull(ipv4Address, ipv6Address),
        dns = listOf(MULLVAD_DNS),
        mtu = null,
        peer = WireGuardPeer(server.publicKey, null, server.ipv4, MULLVAD_PORT, ALL_TRAFFIC, KEEPALIVE_SECONDS),
    )

    is WindscribeAccount -> WireGuardConfig(
        name = server.hostname,
        privateKey = privateKey,
        addresses = addresses,
        dns = dns,
        mtu = null,
        peer = WireGuardPeer(server.publicKey, presharedKey, server.ipv4, port, ALL_TRAFFIC, KEEPALIVE_SECONDS),
    )
}

/** The servers the tunnel may use now: the stored list through the filter (and the Free plan for Windscribe). */
public fun ProviderRelays.candidates(account: ProviderAccount?, filter: ServerFilter, freeOnly: Boolean): List<ProviderServer> = if (account == null) emptyList() else servers.matching(filter, freeOnly && account is WindscribeAccount)

// why: a provider whose filter matches nothing still counts, so requests fail closed instead of leaving directly
internal fun tunnelWanted(on: Boolean, source: TunnelSource, servers: List<TunnelServer>, account: ProviderAccount?): Boolean = on && when (source) {
    TunnelSource.FILES -> servers.isNotEmpty()
    TunnelSource.PROVIDER -> account != null
}

/** Why a provider could not be added. */
public enum class ProviderFailure { BAD_ACCOUNT_NUMBER, INVALID_ACCOUNT, TOO_MANY_DEVICES, BAD_CONFIG, NO_PRESHARED_KEY, NO_SERVERS, NETWORK }

/** The result of adding a provider account. */
public sealed interface ProviderAdd {
    /** The account is stored with [servers] relays. */
    public data class Added(val kind: ProviderKind, val servers: Int) : ProviderAdd

    /** Nothing was stored; [reason] says why. */
    public data class Failed(val reason: ProviderFailure, val detail: String? = null, val problem: ConfigProblem? = null) : ProviderAdd
}

/** How long a stored relay list stays fresh. */
public const val RELAY_REFRESH_MILLIS: Long = 24 * 60 * 60 * 1000L

internal suspend fun fetchProviderServers(http: HttpClient, kind: ProviderKind, nowMillis: Long): List<ProviderServer> {
    val url = if (kind == ProviderKind.MULLVAD) MULLVAD_RELAYS_URL else windscribeServersUrl(nowMillis)
    val text = http.get(url) { expectSuccess = true }.bodyAsText()
    val servers = if (kind == ProviderKind.MULLVAD) parseMullvadRelays(text) else parseWindscribeServers(text)
    if (servers.isEmpty()) throw ServerListException("empty")
    return servers
}

private fun Throwable.listFailure(): ProviderAdd.Failed = if (this is ServerListException) ProviderAdd.Failed(ProviderFailure.NO_SERVERS, message) else ProviderAdd.Failed(ProviderFailure.NETWORK, message)

/** The WireGuard provider account (Mullvad, Windscribe) and its relay list (ADR 0009), stored in [library]'s device settings. */
public class TunnelProviders(private val library: Library) {
    private suspend fun storeProvider(account: ProviderAccount, servers: List<ProviderServer>) {
        library.set(TunnelRelaysPref, ProviderRelays(library.clock(), servers))
        library.set(TunnelProviderPref, account)
        library.set(TunnelProviderCurrentPref, "")
        library.set(TunnelFilterPref, ServerFilter())
        library.set(TunnelSourcePref, TunnelSource.PROVIDER)
    }

    /** Registers this device on a Mullvad account and stores it with the relay list, replacing any stored account. */
    public suspend fun addMullvad(accountNumber: String, outside: HttpClient = outsideTunnelHttp): ProviderAdd {
        val number = normalizeMullvadAccount(accountNumber) ?: return ProviderAdd.Failed(ProviderFailure.BAD_ACCOUNT_NUMBER)
        if (library.prefValue(TunnelProviderPref) != null) remove(outside)
        val api = MullvadApi(outside)
        val account = try {
            api.login(number)
        } catch (e: CancellationException) {
            throw e
        } catch (e: MullvadException) {
            val reason = when (e.error) {
                MullvadError.INVALID_ACCOUNT -> ProviderFailure.INVALID_ACCOUNT
                MullvadError.MAX_DEVICES_REACHED -> ProviderFailure.TOO_MANY_DEVICES
                else -> ProviderFailure.NETWORK
            }
            return ProviderAdd.Failed(reason, e.message)
        } catch (e: IOException) {
            return ProviderAdd.Failed(ProviderFailure.NETWORK, e.message)
        }
        val servers = try {
            fetchProviderServers(outside, ProviderKind.MULLVAD, library.clock())
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the device was registered a moment ago; leaving it would use up one of the account's device slots
            runCatching { api.removeDevice(api.token(account.accountNumber), account.deviceId) }
            return e.listFailure()
        }
        storeProvider(account, servers)
        return ProviderAdd.Added(ProviderKind.MULLVAD, servers.size)
    }

    /** Stores the Windscribe account in [text] (a WireGuard config with a preshared key) with the relay list, replacing any stored account. */
    public suspend fun addWindscribe(text: String, outside: HttpClient = outsideTunnelHttp): ProviderAdd {
        val account = when (val r = parseWindscribeConfig(text)) {
            is WindscribeImport.Ok -> r.account
            is WindscribeImport.Invalid -> return ProviderAdd.Failed(ProviderFailure.BAD_CONFIG, problem = r.problem)
            WindscribeImport.NoPresharedKey -> return ProviderAdd.Failed(ProviderFailure.NO_PRESHARED_KEY)
        }
        if (library.prefValue(TunnelProviderPref) != null) remove(outside)
        val servers = try {
            fetchProviderServers(outside, ProviderKind.WINDSCRIBE, library.clock())
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // why: the failure is reported, never fatal here; CancellationException is rethrown above
            return e.listFailure()
        }
        storeProvider(account, servers)
        return ProviderAdd.Added(ProviderKind.WINDSCRIBE, servers.size)
    }

    /** Removes the stored account; a Mullvad device is deleted on the account first. Returns whether that worked; the local removal always happens. */
    public suspend fun remove(outside: HttpClient = outsideTunnelHttp): Boolean {
        val account = library.prefValue(TunnelProviderPref)
        val remote = if (account is MullvadAccount) {
            try {
                val api = MullvadApi(outside)
                api.removeDevice(api.token(account.accountNumber), account.deviceId)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (ignored: Exception) {
                false
            }
        } else {
            true
        }
        library.set(TunnelProviderPref, null)
        library.set(TunnelRelaysPref, ProviderRelays())
        library.set(TunnelProviderCurrentPref, "")
        library.set(TunnelFilterPref, ServerFilter())
        library.set(TunnelFreeOnlyPref, false)
        library.set(TunnelSourcePref, TunnelSource.FILES)
        if (library.prefValue(TunnelServersPref).isEmpty()) library.set(TunnelOnPref, false)
        return remote
    }

    /** Fetches the relay list again when it is a day old or forced, through the app client and so through the tunnel; true when the list changed. */
    public suspend fun refreshRelays(force: Boolean = false): Boolean {
        val account = library.prefValue(TunnelProviderPref)
        if (account == null) return false
        val age = library.clock() - library.prefValue(TunnelRelaysPref).fetchedAtMillis
        if (!force && age < RELAY_REFRESH_MILLIS) return false
        val servers = try {
            fetchProviderServers(library.http, account.kind, library.clock())
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Exception) {
            return false
        }
        storeRelays(servers)
        return true
    }

    private suspend fun storeRelays(servers: List<ProviderServer>) = library.set(TunnelRelaysPref, ProviderRelays(library.clock(), servers))
}
