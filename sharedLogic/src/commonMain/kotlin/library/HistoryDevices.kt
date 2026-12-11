package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** Which device's history and stats to show (docs/sync.md). */
public sealed interface DeviceFilter {
    /** Every row, with or without a device. */
    public data object All : DeviceFilter

    /** Rows of the device with this sync id, this one included. */
    public data class On(val deviceId: String) : DeviceFilter

    /** Rows from before devices were recorded. */
    public data object Unknown : DeviceFilter

    /** Whether a row of [deviceId] is under this filter. */
    public fun takes(deviceId: String?): Boolean = when (this) {
        All -> true
        is On -> deviceId == this.deviceId
        Unknown -> deviceId == null
    }
}

/** One chip of the device row. [name]: the paired device's name, or the last one its rows carry; null for this device and [DeviceFilter.Unknown]. */
public data class DeviceChoice(val filter: DeviceFilter, val name: String?, val thisDevice: Boolean = false)

/** A device seen in history or sessions, with the name on its newest row; [deviceId] null gathers the rows without one. */
public data class SeenDevice(val deviceId: String?, val deviceName: String?, val atMillis: Long)

/** An item a device has a watch session of. */
public data class ItemDevice(val source: String, val itemId: String, val deviceId: String)

/** This device's sync id and name, for the rows it writes; the id exists with sync off too. */
internal suspend fun Library.thisDevice(): Pair<String, String> = deviceSync.identity().id to deviceSync.name()

/**
 * [entries] under [device]: a row counts for the device that wrote it and for every device with a session of its item ([sessions]);
 * [DeviceFilter.Unknown] keeps rows that count for no device.
 */
public fun filterHistory(entries: List<HistoryEntry>, sessions: List<ItemDevice>, device: DeviceFilter): List<HistoryEntry> {
    if (device == DeviceFilter.All) return entries
    val byItem = sessions.groupBy({ it.source to it.itemId }, { it.deviceId })
    return entries.filter { e ->
        val devices = listOfNotNull(e.deviceId) + byItem[e.source to e.itemId].orEmpty()
        when (device) {
            is DeviceFilter.On -> device.deviceId in devices
            else -> devices.isEmpty()
        }
    }
}

/**
 * The chips after All for [me], the paired devices ([paired], id to name, in their order) and the devices [seen] in the rows:
 * this device, the paired ones, removed ones that still have rows (by name), then the unknown one. Empty when there is at most one device.
 */
public fun deviceChoices(me: String, paired: List<Pair<String, String>>, seen: List<SeenDevice>): List<DeviceChoice> {
    val others = paired.filter { it.first != me }
    val known = others.map { it.first }.toSet() + me
    val removed = seen.mapNotNull { s -> s.deviceId?.takeIf { it !in known }?.let { DeviceChoice(DeviceFilter.On(it), s.deviceName ?: it.take(8)) } }
        .sortedBy { it.name?.lowercase() }
    val devices = listOf(DeviceChoice(DeviceFilter.On(me), null, thisDevice = true)) + others.map { (id, name) -> DeviceChoice(DeviceFilter.On(id), name) } + removed
    if (devices.size < 2) return emptyList()
    return if (seen.any { it.deviceId == null }) devices + DeviceChoice(DeviceFilter.Unknown, null) else devices
}

/** The device chips of History and Stats, kept current (docs/sync.md). */
public fun Library.deviceChoices(): Flow<List<DeviceChoice>> = flow {
    val me = deviceSync.identity().id
    emitAll(combine(db.sync().observeDevices(), db.history().observeDevices()) { paired, seen -> deviceChoices(me, paired.map { it.id to it.name }, seen) })
}
