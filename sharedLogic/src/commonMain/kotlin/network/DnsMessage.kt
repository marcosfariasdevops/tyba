package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import okio.Buffer
import okio.IOException

/** The record types of an address lookup, with the size of the address each holds. */
internal enum class DnsType(val code: Int, val size: Int) { A(1, 4), AAAA(28, 16) }

private const val HEADER_SIZE = 12
private const val CLASS_IN = 1
private const val RECURSION_DESIRED = 0x0100
private const val RESPONSE_FLAG = 0x8000
private const val RESPONSE_CODE = 0x000f
private const val NO_ERROR = 0
private const val POINTER = 0xc0
private const val MAX_LABEL = 63
private const val MAX_NAME = 253
private const val ASCII = 0x7f
private const val BYTE = 0xff

/** The DNS query (RFC 1035) for [host]'s [type] records; throws [IOException] when [host] is not a name DNS can ask for. */
internal fun dnsQuery(host: String, type: DnsType): ByteArray {
    val name = host.removeSuffix(".")
    val labels = name.split('.')
    if (name.length !in 1..MAX_NAME || name.any { it <= ' ' || it.code >= ASCII } || labels.any { it.length !in 1..MAX_LABEL }) throw IOException("not a DNS name: $host")
    val query = Buffer()
    // why: RFC 8484 asks for the id 0, so the answers of a caching resolver match
    query.writeShort(0).writeShort(RECURSION_DESIRED).writeShort(1).writeShort(0).writeShort(0).writeShort(0)
    for (label in labels) query.writeByte(label.length).writeUtf8(label)
    return query.writeByte(0).writeShort(type.code).writeShort(CLASS_IN).readByteArray()
}

/** The addresses of [type] the DNS response [message] holds, in order; none when the name has none. Throws [IOException] on an error answer or a malformed one. */
internal fun dnsAddresses(message: ByteArray, type: DnsType): List<IpAddress> = DnsReader(message).addresses(type)

// why: the bytes come from the network, so every read is checked against the end and no name is followed through its pointers
private class DnsReader(private val message: ByteArray) {
    private var at = 0

    fun addresses(type: DnsType): List<IpAddress> {
        skip(Short.SIZE_BYTES)
        val flags = short()
        if (flags and RESPONSE_FLAG == 0) throw malformed()
        val code = flags and RESPONSE_CODE
        if (code != NO_ERROR) throw IOException("the resolver answered with the error $code")
        val questions = short()
        val answers = short()
        at = HEADER_SIZE
        repeat(questions) {
            skipName()
            skip(2 * Short.SIZE_BYTES)
        }
        val found = mutableListOf<IpAddress>()
        repeat(answers) {
            skipName()
            val answerType = short()
            val answerClass = short()
            skip(Int.SIZE_BYTES)
            val size = short()
            val start = at
            skip(size)
            if (answerType == type.code && answerClass == CLASS_IN) {
                if (size != type.size) throw malformed()
                found += IpAddress(message.copyOfRange(start, at))
            }
        }
        return found
    }

    private fun skipName() {
        while (true) {
            val length = byte()
            when {
                length == 0 -> return
                length and POINTER == POINTER -> return skip(1)
                length > MAX_LABEL -> throw malformed()
                else -> skip(length)
            }
        }
    }

    private fun byte(): Int {
        skip(1)
        return message[at - 1].toInt() and BYTE
    }

    private fun short(): Int = (byte() shl Byte.SIZE_BITS) or byte()

    private fun skip(count: Int) {
        if (count > message.size - at) throw malformed()
        at += count
    }

    private fun malformed() = IOException("a malformed DNS answer")
}
