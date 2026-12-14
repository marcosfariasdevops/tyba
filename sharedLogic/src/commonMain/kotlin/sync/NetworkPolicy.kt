package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Which networks device sync may use (docs/sync.md). */
public enum class SyncNetworkPolicy { AUTOMATIC, WIFI_LIST, ALWAYS }

public val SyncNetworkPolicyPref: Pref<SyncNetworkPolicy> = enumPref("device.sync.network", PrefScope.DEVICE, SyncNetworkPolicy.AUTOMATIC)

private val wifiCodec = ListSerializer(String.serializer())

/** The Wi-Fi names that allow sync under [SyncNetworkPolicy.WIFI_LIST]. */
public val SyncWifiNetworksPref: Pref<List<String>> = Pref(
    "device.sync.wifi",
    PrefScope.DEVICE,
    emptyList(),
    { Json.encodeToString(wifiCodec, it) },
) { v -> runCatching { Json.decodeFromString(wifiCodec, v) }.getOrNull() }

/** Under [SyncNetworkPolicy.WIFI_LIST], also sync over a VPN. */
public val SyncWifiVpnPref: Pref<Boolean> = boolPref("device.sync.wifi.vpn", PrefScope.DEVICE, true)

/** The network facts the platform reports (docs/sync.md); the default (desktop) allows everything. */
public data class SyncNetwork(
    val connected: Boolean = true,
    val unmetered: Boolean = true,
    val vpn: Boolean = false,
    val wifi: String? = null,
    val powerSave: Boolean = false,
)

/** [ALL]: sync and dial every member; [MANUAL_ONLY]: dial only members with a manual address (a VPN); [NONE]: sync stops. */
public enum class NetworkVerdict { ALL, MANUAL_ONLY, NONE }

/** What device sync may do on [net] under the user's policy; battery saver pauses it unless the app is [onScreen]. */
public fun networkVerdict(policy: SyncNetworkPolicy, wifiNetworks: List<String>, vpnToo: Boolean, net: SyncNetwork, onScreen: Boolean): NetworkVerdict = when {
    net.powerSave && !onScreen -> NetworkVerdict.NONE

    policy == SyncNetworkPolicy.ALWAYS -> NetworkVerdict.ALL

    !net.connected -> NetworkVerdict.NONE

    policy == SyncNetworkPolicy.AUTOMATIC -> when {
        net.unmetered -> NetworkVerdict.ALL
        net.vpn -> NetworkVerdict.MANUAL_ONLY
        else -> NetworkVerdict.NONE
    }

    net.wifi != null && net.wifi in wifiNetworks -> NetworkVerdict.ALL

    net.vpn && vpnToo -> NetworkVerdict.MANUAL_ONLY

    else -> NetworkVerdict.NONE
}

/** The verdict now and on every change, from the prefs and [SyncHost.network] / [SyncHost.onScreen]. */
public fun Library.syncNetworkVerdict(): Flow<NetworkVerdict> = combine(prefs.pref(SyncNetworkPolicyPref), prefs.pref(SyncWifiNetworksPref), prefs.pref(SyncWifiVpnPref), syncHost.network, syncHost.onScreen, ::networkVerdict).distinctUntilChanged()
