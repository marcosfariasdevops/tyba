package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IpAddress

/** The most bytes one entry of a TXT record holds. */
private const val MAX_ENTRY = 255
private const val BYTE = 0xff

/** A service of [SYNC_SERVICE_TYPE] as one interface sees it: what its TXT record says, its instance name, and where it is. */
internal data class Announced(val txt: Map<String, String>, val instance: String, val port: Int, val addresses: List<IpAddress>)

/** The devices behind [services], this one ([self]) left out: one that is on several interfaces has all their addresses. */
internal fun foundOf(services: List<Announced>, self: String, locals: List<LocalNet>): List<Found> = services.filter { it.txt["id"] != null }.groupBy { it.txt.getValue("id") }.mapNotNull { (id, seen) ->
    val last = seen.last()
    // why: a link-local address means nothing without its interface, which an address to dial does not carry
    val hosts = rankHosts(seen.flatMap { it.addresses }.filter { it.isIpv4 || !it.isLinkLocal }, locals).map { it.hostAddress }
    if (id == self || hosts.isEmpty()) null else Found(id, last.txt["name"] ?: last.instance, hosts, last.port)
}

/** [entries] as the bytes of a TXT record (RFC 6763, 6.1): each `key=value` after its length. A value too long for its entry loses its end. */
internal fun txtRecord(entries: Map<String, String>): ByteArray = entries.map { (key, value) ->
    var text = value
    while ("$key=$text".encodeToByteArray().size > MAX_ENTRY) text = text.dropLast(if (text.last().isLowSurrogate()) 2 else 1)
    "$key=$text".encodeToByteArray().let { byteArrayOf(it.size.toByte()) + it }
}.fold(ByteArray(0), ByteArray::plus)

/** The `key=value` entries of a TXT record; the first of a key counts (RFC 6763, 6.4). */
internal fun readTxtRecord(record: ByteArray): Map<String, String> = buildMap {
    var at = 0
    while (at < record.size) {
        val end = at + 1 + (record[at].toInt() and BYTE)
        if (end > record.size) break
        val entry = record.decodeToString(at + 1, end)
        val key = entry.substringBefore('=', "")
        if (key.isNotEmpty() && key !in this) put(key, entry.substringAfter('='))
        at = end
    }
}
