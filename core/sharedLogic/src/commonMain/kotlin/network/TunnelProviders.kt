package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.secretRefusal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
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

/** The Windscribe port that answered last for the stored account, 0 before any other than the config's did (#1177). */
public val TunnelWindscribePortPref: Pref<Int> =
    Pref("device.net.tunnel.windscribe.port", PrefScope.DEVICE, 0, Int::toString) { it.toIntOrNull()?.takeIf { p -> p in 0..MAX_PORT } }

private const val MAX_PORT = 65535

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
public enum class ProviderFailure { BAD_ACCOUNT_NUMBER, INVALID_ACCOUNT, TOO_MANY_DEVICES, BAD_CONFIG, NO_PRESHARED_KEY, NO_SERVERS, NETWORK, SECRET_NOT_STORED }

/** The result of adding a provider account. */
public sealed interface ProviderAdd {
    /** The account is stored with [servers] relays. */
    public data class Added(val kind: ProviderKind, val servers: Int) : ProviderAdd

    /** Nothing was stored; [reason] says why, and [secret] what the secret store failed with for [ProviderFailure.SECRET_NOT_STORED]. */
    public data class Failed(val reason: ProviderFailure, val detail: String? = null, val problem: ConfigProblem? = null, val secret: SecretFailure? = null) : ProviderAdd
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

/** The WireGuard provider account (Mullvad, Windscribe) and its relay list (ADR 0009), stored in the device settings. */
public class TunnelProviders(
    private val prefs: PrefStore,
    private val http: HttpClient,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    /** [AppNetwork.outsideTunnelHttp], for adding a provider and its first server list (ADR 0009). */
    private val outside: HttpClient,
) {
    // why: one transaction, so the tunnel never tries the old account's port on the new one, and an account the secret store refuses leaves no servers behind
    private suspend fun storeProvider(account: ProviderAccount, servers: List<ProviderServer>): ProviderAdd {
        val refusal = secretRefusal {
            prefs.atOnce {
                prefs.set(TunnelWindscribePortPref, 0)
                prefs.set(TunnelRelaysPref, ProviderRelays(clock(), servers))
                prefs.set(TunnelProviderPref, account)
                prefs.set(TunnelProviderCurrentPref, "")
                prefs.set(TunnelFilterPref, ServerFilter())
                prefs.set(TunnelSourcePref, TunnelSource.PROVIDER)
            }
        }
        return refusal?.notStored() ?: ProviderAdd.Added(account.kind, servers.size)
    }

    private fun SecretFailure.notStored() = ProviderAdd.Failed(ProviderFailure.SECRET_NOT_STORED, secret = this)

    // why: asked before the stored account is removed and a new device is registered, since neither can be taken back
    private suspend fun accountRefusal(): ProviderAdd.Failed? = prefs.secrets.refusal(TunnelProviderPref.key)?.notStored()

    // why: a device left on the account would use up one of its slots; user-triggered and best effort, so a failure of its own is dropped, but a cancellation is not caught
    private suspend fun giveBackDevice(api: MullvadApi, account: MullvadAccount) {
        runCatchingContained { api.removeDevice(api.token(account.accountNumber), account.deviceId) }
    }

    /** Registers this device on a Mullvad account and stores it with the relay list, replacing any stored account. */
    public suspend fun addMullvad(accountNumber: String, outside: HttpClient = this.outside): ProviderAdd {
        val number = normalizeMullvadAccount(accountNumber) ?: return ProviderAdd.Failed(ProviderFailure.BAD_ACCOUNT_NUMBER)
        accountRefusal()?.let { return it }
        if (prefs.prefValue(TunnelProviderPref) != null) remove(outside)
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
        val servers = runCatchingExceptions {
            fetchProviderServers(outside, ProviderKind.MULLVAD, clock())
        }.getOrElse { e ->
            giveBackDevice(api, account)
            return e.listFailure()
        }
        return storeProvider(account, servers).also { if (it is ProviderAdd.Failed) giveBackDevice(api, account) }
    }

    /** Stores the Windscribe account in [text] (a WireGuard config with a preshared key) with the relay list, replacing any stored account. */
    public suspend fun addWindscribe(text: String, outside: HttpClient = this.outside): ProviderAdd {
        val account = when (val r = parseWindscribeConfig(text)) {
            is WindscribeImport.Ok -> r.account
            is WindscribeImport.Invalid -> return ProviderAdd.Failed(ProviderFailure.BAD_CONFIG, problem = r.problem)
            WindscribeImport.NoPresharedKey -> return ProviderAdd.Failed(ProviderFailure.NO_PRESHARED_KEY)
        }
        accountRefusal()?.let { return it }
        if (prefs.prefValue(TunnelProviderPref) != null) remove(outside)
        val servers = runCatchingExceptions {
            fetchProviderServers(outside, ProviderKind.WINDSCRIBE, clock())
        }.getOrElse { e ->
            return e.listFailure()
        }
        return storeProvider(account, servers)
    }

    /** Removes the stored account; a Mullvad device is deleted on the account first. Returns whether that worked; the local removal always happens. */
    public suspend fun remove(outside: HttpClient = this.outside): Boolean {
        val account = prefs.prefValue(TunnelProviderPref)
        val remote = if (account is MullvadAccount) {
            // why: user-triggered; the account's own server is asked to forget the device, and whatever it or the network throws means it was not deleted, which the caller reports
            runCatchingExceptions {
                val api = MullvadApi(outside)
                api.removeDevice(api.token(account.accountNumber), account.deviceId)
                true
            }.getOrDefault(false)
        } else {
            true
        }
        prefs.set(TunnelProviderPref, null)
        prefs.set(TunnelRelaysPref, ProviderRelays())
        prefs.set(TunnelProviderCurrentPref, "")
        prefs.set(TunnelWindscribePortPref, 0)
        prefs.set(TunnelFilterPref, ServerFilter())
        prefs.set(TunnelFreeOnlyPref, false)
        prefs.set(TunnelSourcePref, TunnelSource.FILES)
        if (prefs.prefValue(TunnelServersPref).isEmpty()) prefs.set(TunnelOnPref, false)
        return remote
    }

    /** Fetches the relay list again when it is a day old or forced, through the app client and so through the tunnel; true when the list changed. */
    public suspend fun refreshRelays(force: Boolean = false): Boolean {
        val account = prefs.prefValue(TunnelProviderPref)
        if (account == null) return false
        val age = clock() - prefs.prefValue(TunnelRelaysPref).fetchedAtMillis
        if (!force && age < RELAY_REFRESH_MILLIS) return false
        // why: a one-off refresh at tunnel start-up; a provider that cannot answer keeps the list it has
        val servers = runCatchingExceptions { fetchProviderServers(http, account.kind, clock()) }.getOrElse { return false }
        storeRelays(servers)
        return true
    }

    private suspend fun storeRelays(servers: List<ProviderServer>) = prefs.set(TunnelRelaysPref, ProviderRelays(clock(), servers))
}
