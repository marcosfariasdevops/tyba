package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One device in a connection check: its addresses (null until read) and each address's probe (null while it runs). */
public data class DeviceCheck(val addresses: List<KnownAddress>? = null, val probes: Map<String, Probe?> = emptyMap()) {
    /** Every address answered, or the device has none. */
    val done: Boolean get() = addresses != null && addresses.all { probes[it.address] != null }
}

/** A probe of an address the user typed; [result] is null while it runs. */
public data class TypedProbe(val address: String, val result: Probe? = null)

/** What a [ConnectionCheck] shows. */
public data class CheckState(
    /** Whether any round was started. */
    val started: Boolean = false,
    val devices: Map<String, DeviceCheck> = emptyMap(),
    val typed: TypedProbe? = null,
) {
    /** A round runs: some device of it has not answered. */
    val running: Boolean get() = devices.values.any { !it.done }
}

/** Settings' connection check (docs/sync.md): what answers at each known address of the group's devices, and at an address the user types. */
public class ConnectionCheck internal constructor(
    private val scope: CoroutineScope,
    private val known: suspend (deviceId: String) -> List<KnownAddress>,
    private val dial: suspend (address: String) -> Probe,
) {
    private val flow = MutableStateFlow(CheckState())
    public val state: StateFlow<CheckState> = flow.asStateFlow()
    private var round: Job? = null
    private var typedJob: Job? = null

    /** Starts a round over [deviceIds]: the round before is cancelled and forgotten. */
    public fun start(deviceIds: List<String>) {
        round?.cancel()
        flow.update { it.copy(started = true, devices = deviceIds.associateWith { DeviceCheck() }) }
        lateinit var job: Job

        // why: a late answer of a cancelled round must not show in the new one
        fun current() = round === job
        fun write(id: String, change: (DeviceCheck) -> DeviceCheck) {
            flow.update { s -> if (!current() || id !in s.devices) s else s.copy(devices = s.devices + (id to change(s.devices.getValue(id)))) }
        }
        // why: lazy, so `round` is set before the first write checks it; on a multi-thread scope the job could write first and be dropped as stale
        job = scope.launch(start = CoroutineStart.LAZY) {
            deviceIds.forEach { id ->
                launch {
                    val list = try {
                        known(id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                    write(id) { DeviceCheck(list, list.associate { it.address to null }) }
                    list.forEach { a ->
                        launch {
                            val p = try {
                                dial(a.address)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                Probe(a.address, Reach.NO_ROUTE)
                            }
                            write(id) { it.copy(probes = it.probes + (a.address to p)) }
                        }
                    }
                }
            }
        }
        round = job
        job.start()
    }

    /** Probes [address] (trimmed); one running before is cancelled. */
    public fun probe(address: String) {
        typedJob?.cancel()
        val a = address.trim()
        flow.update { it.copy(typed = TypedProbe(a)) }
        typedJob = scope.launch {
            val p = try {
                dial(a)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Probe(a, Reach.NO_ROUTE)
            }
            flow.update { s -> if (s.typed?.address == a) s.copy(typed = TypedProbe(a, p)) else s }
        }
    }

    /** Forgets the typed probe, cancelling it if it runs. */
    public fun clearTyped() {
        typedJob?.cancel()
        flow.update { it.copy(typed = null) }
    }
}

/** A connection check over this service, its probes running in [scope] (the screen's). */
public fun SyncService.connectionCheck(scope: CoroutineScope): ConnectionCheck = ConnectionCheck(scope, { knownAddresses(it) }, { probe(it) })
