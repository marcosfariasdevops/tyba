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
import java.io.IOException

/** Where the tunnel's servers come from: imported config files, or the relay list of a provider account. */
public enum class TunnelSource { FILES, PROVIDER }

/** The stored relay list of the provider account and when it was fetched. */
@Serializable
public data class ProviderRelays(val fetchedAtMillis: Long = 0, val servers: List<ProviderServer> = emptyList())

// why: these hold keys and the account number, so they are device-only and no backup or sync carries them (ADR 0094)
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
