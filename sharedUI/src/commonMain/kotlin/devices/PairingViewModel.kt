package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.CheckState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ConnectionCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Found
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PairLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PairingState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.connectionCheck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the pairing dialog draws (docs/sync.md): the pairing's step, the devices found nearby that are neither this one nor paired, and this device's pair link once it listens. */
@Immutable
internal data class PairUiState(val pairing: PairingState? = null, val others: List<Found> = emptyList(), val link: PairLink? = null)

/** What the connection check draws (docs/sync.md): the port this device listens on, discovery and what it found, the paired devices and the check of their addresses. */
@Immutable
internal data class NetworkCheckUiState(
    val port: Int? = null,
    val discovering: Boolean = false,
    val found: List<Found> = emptyList(),
    val devices: List<SyncDevice> = emptyList(),
    val check: CheckState = CheckState(),
    /** The person has not let the app use the local network, so discovery finds nothing. */
    val localNetworkRefused: Boolean = false,
)

/** The pairing dialog's and the connection check's state. */
@Immutable
internal data class PairingUiState(val pair: PairUiState = PairUiState(), val check: NetworkCheckUiState = NetworkCheckUiState())

/** What the pairing dialog and the connection check do, as plain functions (docs/ui.md). */
internal class PairingEvents(
    /** Opens pairing and, with a link, pairs to it. */
    val onOpen: (link: String?) -> Unit,
    val onClose: () -> Unit,
    val onPairTo: (text: String) -> Unit,
    val onPairFound: (Found) -> Unit,
    val onAnswer: (peerId: String, accepted: Boolean) -> Unit,
    /** A connection check opens: it starts from nothing. */
    val onCheckOpen: () -> Unit,
    val onCheckClose: () -> Unit,
    val onCheckDevices: (ids: List<String>) -> Unit,
    val onProbe: (address: String) -> Unit,
    val onClearTyped: () -> Unit,
)

/**
 * Pairing a device and checking the connection over [sync] (docs/sync.md, docs/ui.md). One check runs per opened connection-check dialog: [PairingEvents.onCheckOpen]
 * starts it from nothing and [PairingEvents.onCheckClose] stops it, as the dialog did when it held the check itself.
 * why: one [opening] job and one check per instance is enough: App and Settings each take their own instance from their own ViewModel store, and within one
 * only one connection-check dialog is ever open (Settings opens it from the card, or from the pairing dialog that waits under it).
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class PairingViewModel(private val sync: SyncService) : ViewModel() {
    private val check = MutableStateFlow<ConnectionCheck?>(null)
    private var checkJob: Job? = null
    private var opening: Job? = null

    private val devices = sync.devices()

    // why: null until this device's identity is read, as the dialog's first frame had it
    private val me = flow<String?> { emit(sync.deviceId()) }.onStart { emit(null) }

    private val link = sync.boundPort.mapLatest { sync.pairLink() }.onStart<PairLink?> { emit(null) }

    private val pair = combine(sync.pairing, sync.found, devices, me, link) { state, found, members, id, l ->
        PairUiState(state, found.filter { f -> f.deviceId != id && members.none { it.id == f.deviceId } }, l)
    }

    private val checkUi = combine(sync.boundPort, sync.discovering, sync.found, devices, check.flatMapLatest { it?.state ?: flowOf(CheckState()) }, ::NetworkCheckUiState)
        .combine(sync.localNetworkRefused) { state, refused -> state.copy(localNetworkRefused = refused) }

    val uiState: StateFlow<PairingUiState> = combine(pair, checkUi, ::PairingUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), PairingUiState(PairUiState(sync.pairing.value), NetworkCheckUiState(sync.boundPort.value, sync.discovering.value, sync.found.value, localNetworkRefused = sync.localNetworkRefused.value)))

    val events: PairingEvents = PairingEvents(::open, ::close, ::pairTo, ::pairFound, sync::answer, ::openCheck, ::closeCheck, ::checkDevices, ::probe, ::clearTyped)

    fun open(link: String?) {
        opening?.cancel()
        opening = viewModelScope.launch {
            sync.openPairing()
            if (link != null) sync.pairTo(link)
        }
    }

    // why: a dialog closed while pairing still opens must not leave the server listening after it
    fun close() {
        opening?.cancel()
        opening = null
        sync.closePairing()
    }

    fun pairTo(text: String) {
        viewModelScope.launch { sync.pairTo(text) }
    }

    fun pairFound(found: Found) {
        viewModelScope.launch { sync.pair(found.addresses, expect = found.deviceId) }
    }

    fun openCheck() {
        checkJob?.cancel()
        val job = SupervisorJob(viewModelScope.coroutineContext[Job])
        checkJob = job
        sync.searchAgain()
        check.value = sync.connectionCheck(CoroutineScope(viewModelScope.coroutineContext + job))
    }

    fun closeCheck() {
        checkJob?.cancel()
        checkJob = null
        check.value = null
    }

    fun checkDevices(ids: List<String>) {
        sync.searchAgain()
        check.value?.start(ids)
    }

    fun probe(address: String) {
        check.value?.probe(address)
    }

    fun clearTyped() {
        check.value?.clearTyped()
    }

    private companion object {
        // why: the dialogs keep their state through a configuration change, then stop once nothing reads them
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
