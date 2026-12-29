package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Address
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HOUR_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/** The calls of one hour to one address ([Address]). */
@Serializable
public data class AddressCount(val host: String, val path: String, val calls: Int, val refusals: Int = 0, val failures: Int = 0, val answerMillis: Long = 0)

/** The addresses asked in one hour, starting at [hour] (epoch millis). */
@Serializable
public data class AddressHour(val hour: Long, val addresses: List<AddressCount>)

/** The addresses each source asked in the last 24 h. */
public typealias AddressLog = Map<String, List<AddressHour>>

private fun AddressHour.toCallCount(): CallCount = CallCount(addresses = addresses.associate { Address(it.host, it.path) to CallCount(it.calls, it.refusals, it.failures, it.answerMillis) })

/** The addresses of [counts] added to the hour of [now]; hours older than 24 h dropped, of every source. */
public fun AddressLog.withAddresses(counts: Map<String, CallCount>, now: Long): AddressLog {
    val hour = now - now % HOUR_MILLIS
    val log = mapValues { (_, hours) -> hours.filter { it.hour > now - DAY_MILLIS } }.toMutableMap()
    counts.filterValues { it.addresses.isNotEmpty() }.forEach { (source, count) ->
        val hours = log[source].orEmpty()
        val current = hours.firstOrNull { it.hour == hour }?.toCallCount() ?: CallCount()
        val addresses = (current + CallCount(addresses = count.addresses)).addresses.map { (a, c) -> AddressCount(a.host, a.path, c.calls, c.refusals, c.failures, c.answerMillis) }
        log[source] = (hours.filter { it.hour != hour } + AddressHour(hour, addresses)).sortedBy { it.hour }
    }
    return log.filterValues { it.isNotEmpty() }
}

/** The addresses [source] asked in the 24 h before [now], as a count that holds nothing else. */
public fun AddressLog.last24h(source: String, now: Long): CallCount = this[source].orEmpty().filter { it.hour > now - DAY_MILLIS }.fold(CallCount()) { acc, h -> acc + h.toCallCount() }

private val addressLogSerializer = MapSerializer(String.serializer(), ListSerializer(AddressHour.serializer()))

// why: one row apart from the stats, which every card reads, and so that any write can age out every source's addresses
public val AddressLogPref: Pref<AddressLog> = Pref(
    "${DEVICE_PREFIX}updates.addresses",
    PrefScope.DEVICE,
    emptyMap(),
    { lenientJson.encodeToString(addressLogSerializer, it) },
) { runCatching { lenientJson.decodeFromString(addressLogSerializer, it) }.getOrNull() }
