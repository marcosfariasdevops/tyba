package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.CheckState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ConnectionCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceNamePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.KnownAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ReviewRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RowKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOverview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiNetworksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiVpnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.connectionCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.networkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.onPref
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What this device's sync is doing and may do (Settings › Devices › This device). */
internal data class NetworkUiState(
    val reachable: Boolean = false,
    val policy: SyncNetworkPolicy = SyncNetworkPolicy.AUTOMATIC,
    val wifiNetworks: List<String> = emptyList(),
    val vpn: Boolean = true,
    val network: SyncNetwork = SyncNetwork(),
    val verdict: NetworkVerdict = NetworkVerdict.ALL,
)

/** The open device's page: its addresses, the VPN address saved for it and the connection check of this visit. */
internal data class DevicePageState(val addresses: List<KnownAddress> = emptyList(), val savedAddress: String = "", val check: CheckState = CheckState())

/** The rows that await review after a long-off re-enable, with the names of the devices they came from; [me] is this device's id once known. */
internal data class SyncReviewState(val rows: List<ReviewRow> = emptyList(), val me: String? = null, val names: Map<String, String> = emptyMap())

/**
 * What Settings › Devices draws (docs/ui.md). [overview] is null until the first answer; [open] is the id of the device whose page is open, null for the list.
 */
internal data class DevicesUiState(
    val syncOn: Boolean = false,
    val paused: Boolean = false,
    val name: String = "",
    val port: Int? = null,
    val net: NetworkUiState = NetworkUiState(),
    val relayOn: Boolean = false,
    val relayAllowed: Boolean = true,
    val proxied: Boolean = false,
    val syncedTypes: Set<SyncType> = SyncType.entries.toSet(),
    val overview: SyncOverview? = null,
    val open: String? = null,
    val page: DevicePageState = DevicePageState(),
    val review: SyncReviewState = SyncReviewState(),
)

/**
 * Settings › Devices over [sync], [host] and [prefs] (docs/ui.md): this device's card, its network policy, the paired devices, one device's page and the rows to review.
 * The open device lives in [handle], so it survives process death.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DevicesViewModel(
    private val sync: SyncService,
    private val host: SyncHost,
    private val prefs: PrefStore,
    private val handle: SavedStateHandle,
) : ViewModel() {
    private val open = handle.getMutableStateFlow<String?>(OPEN, null)

    // why: one check per visit of a device's page, so a page opened later starts from nothing
    private val check = MutableStateFlow<ConnectionCheck?>(null)

    private val policy = prefs.prefState(SyncNetworkPolicyPref)
    private val wifi = prefs.prefState(SyncWifiNetworksPref)
    private val vpn = prefs.prefState(SyncWifiVpnPref)

    private val card = combine(prefs.prefState(SyncOnPref), prefs.prefState(SyncPausedPref), prefs.prefState(DeviceNamePref), sync.boundPort) { on, paused, name, port ->
        Card(on, paused, name ?: host.deviceName, port)
    }

    private val verdict = combine(policy, wifi, vpn, host.network, host.onScreen, ::networkVerdict).distinctUntilChanged()

    private val network = combine(prefs.prefState(SyncReachablePref), policy, wifi, vpn, host.network) { reachable, p, w, v, n -> NetworkUiState(reachable, p, w, v, n) }
        .let { prefsAndNet -> combine(prefsAndNet, verdict) { n, v -> n.copy(verdict = v) } }

    private val relay = combine(prefs.prefState(RelayOnPref), host.relayAllowed, prefs.prefState(ProxyPref)) { on, allowed, proxy -> Relay(on, allowed, proxy != null) }

    private val types = combine(SyncType.entries.map { prefs.prefState(it.onPref) }) { on -> SyncType.entries.filterIndexed { i, _ -> on[i] }.toSet() }

    // why: no value until the first answer, so the list shows nothing instead of "no devices paired"
    private val overview: Flow<SyncOverview?> = sync.overview().onStart<SyncOverview?> { emit(null) }

    private val facts = combine(open, sync.found, sync.peers()) { id, found, peers -> Triple(id, found, peers.firstOrNull { it.deviceId == id }) }
        .mapLatest { (id, _, stored) -> if (id == null) Facts() else Facts(sync.knownAddresses(id), stored?.address.orEmpty()) }

    private val page = combine(facts, check.flatMapLatest { it?.state ?: flowOf(CheckState()) }) { f, c -> DevicePageState(f.addresses, f.saved, c) }

    private val review = combine(sync.store.review(), sync.devices(), flow<String?> { emit(sync.store.deviceId()) }) { rows, devices, me ->
        SyncReviewState(rows, me, devices.associate { it.id to it.name })
    }

    private val data = combine(types, overview, open, page, review) { t, o, op, p, r -> Data(t, o, op, p, r) }

    val uiState: StateFlow<DevicesUiState> = combine(card, network, relay, data) { c, n, r, d ->
        DevicesUiState(c.on, c.paused, c.name, c.port, n, r.on, r.allowed, r.proxied, d.types, d.overview, d.open, d.page, d.review)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), DevicesUiState(name = host.deviceName))

    fun setSyncOn(on: Boolean) = write(SyncOnPref, on)

    fun setPaused(paused: Boolean) = write(SyncPausedPref, paused)

    fun rename(name: String) {
        viewModelScope.launch { sync.rename(name) }
    }

    fun syncNow() = sync.syncNow()

    fun setReachable(on: Boolean) = write(SyncReachablePref, on)

    fun setPolicy(policy: SyncNetworkPolicy) = write(SyncNetworkPolicyPref, policy)

    fun setWifiNetworks(networks: List<String>) = write(SyncWifiNetworksPref, networks)

    fun setVpn(on: Boolean) = write(SyncWifiVpnPref, on)

    fun setRelay(on: Boolean) = write(RelayOnPref, on)

    fun setSyncType(type: SyncType, on: Boolean) {
        viewModelScope.launch { sync.selection.setSyncs(type, on) }
    }

    fun openDevice(id: String) {
        open.value = id
    }

    fun closeDevice() {
        open.value = null
        check.value = null
    }

    /** Checks the addresses of the device [id]; the round before is dropped. */
    fun checkDevice(id: String) {
        val current = check.value ?: sync.connectionCheck(viewModelScope).also { check.value = it }
        current.start(listOf(id))
    }

    fun setAddress(id: String, address: String) {
        viewModelScope.launch { sync.setAddress(id, address) }
    }

    fun removeDevice(id: String) {
        viewModelScope.launch {
            sync.remove(id)
            closeDevice()
        }
    }

    fun restore(keys: List<RowKey>) {
        viewModelScope.launch { sync.store.restore(keys) }
    }

    fun discard(keys: List<RowKey>) {
        viewModelScope.launch { sync.store.discard(keys) }
    }

    private fun <T> write(pref: Pref<T>, value: T) {
        viewModelScope.launch { prefs.set(pref, value) }
    }

    private data class Card(val on: Boolean, val paused: Boolean, val name: String, val port: Int?)

    private data class Relay(val on: Boolean, val allowed: Boolean, val proxied: Boolean)

    private data class Facts(val addresses: List<KnownAddress> = emptyList(), val saved: String = "")

    private data class Data(val types: Set<SyncType>, val overview: SyncOverview?, val open: String?, val page: DevicePageState, val review: SyncReviewState)

    private companion object {
        const val OPEN = "open"

        // why: the cards keep running through a configuration change, then stop once nothing reads them
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
