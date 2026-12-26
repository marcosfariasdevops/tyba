package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

// why: the few fixed pieces of a device's certificate (ADR 0007), for a platform whose own libraries write no X.509; the JVM and Android keep Bouncy Castle and java.security

private const val INTEGER = 0x02
private const val BIT_STRING = 0x03
private const val UTC_TIME = 0x17
private const val GENERALIZED_TIME = 0x18
private const val SEQUENCE = 0x30

/** The explicit `[0]` around a certificate's version. */
private const val VERSION = 0xA0

private const val LONG_LENGTH = 0x80

// why: a year past this one does not fit UTCTime's two digits (RFC 5280, 4.1.2.5)
private const val LAST_SHORT_YEAR = 2049

/** A GeneralizedTime as RFC 5280 (4.1.2.5.2) writes it: to the second, in UTC. */
private val FULL_TIME = Regex("""(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})Z""")

/** `ecdsa-with-SHA256`, as an AlgorithmIdentifier. */
private val ECDSA_SHA256 = "300a06082a8648ce3d040302".hexToByteArray()

/** The name `CN=tyba`. */
private val TYBA = "300f310d300b06035504030c0474796261".hexToByteArray()

/** Version 3, in its `[0]`. */
private val V3 = "a003020102".hexToByteArray()

/** What comes before the point's 64 bytes in every SubjectPublicKeyInfo of an uncompressed P-256 key. */
private val P256_PREFIX = "3059301306072a8648ce3d020106082a8648ce3d03010703420004".hexToByteArray()
private const val P256_POINT_SIZE = 64

/**
 * A self-signed certificate over [publicKey] (the SubjectPublicKeyInfo of a P-256 key): subject and issuer CN=tyba, SHA256withECDSA.
 * [serial] is read as a positive number, and [sign] returns the DER signature of the bytes it is given.
 */
internal fun selfSignedCertificate(publicKey: ByteArray, serial: ByteArray, notBefore: Instant, notAfter: Instant, sign: (ByteArray) -> ByteArray): ByteArray {
    requireP256(publicKey)
    val validity = der(SEQUENCE, derTime(notBefore), derTime(notAfter))
    val signed = der(SEQUENCE, V3, derPositive(serial), ECDSA_SHA256, TYBA, validity, TYBA, publicKey)
    return der(SEQUENCE, signed, ECDSA_SHA256, der(BIT_STRING, byteArrayOf(0), sign(signed)))
}

/** The SubjectPublicKeyInfo in the X.509 certificate [certificate]; IllegalArgumentException when it is not one certificate, or its key is not an uncompressed P-256 one. */
internal fun p256KeyOf(certificate: ByteArray): ByteArray = read(certificate).key

/**
 * Refuses [certificate] with IllegalArgumentException unless it is valid at [now] and its own P-256 key signed it with SHA256withECDSA, for a
 * platform whose TLS leaves that check to the app. [verify] says whether a key (SubjectPublicKeyInfo) made the DER signature of the signed bytes.
 */
internal fun requireSelfSigned(certificate: ByteArray, now: Instant, verify: (key: ByteArray, signed: ByteArray, signature: ByteArray) -> Boolean) {
    val read = read(certificate)
    val validity = DerReader(read.validity).enter(SEQUENCE)
    require(now >= validity.time()) { "not valid yet" }
    require(now <= validity.time()) { "expired" }
    validity.end()
    require(read.algorithm.contentEquals(ECDSA_SHA256)) { "not signed with SHA256withECDSA" }
    // why: the first octet of a bit string counts its unused bits, and a signature has none
    val signature = DerReader(read.signature).content(BIT_STRING)
    require(signature.isNotEmpty() && signature[0] == 0.toByte()) { "a signature of odd bits" }
    require(verify(read.key, read.signed, signature.copyOfRange(1, signature.size))) { "not self-signed" }
}

/** The parts of a certificate that are read here, each with its tag and length. */
private class Certificate(val signed: ByteArray, val algorithm: ByteArray, val signature: ByteArray, val validity: ByteArray, val key: ByteArray)

private fun read(certificate: ByteArray): Certificate {
    val whole = DerReader(certificate)
    val parts = whole.enter(SEQUENCE)
    whole.end()
    val signed = parts.take(SEQUENCE)
    val algorithm = parts.take(SEQUENCE)
    val signature = parts.take(BIT_STRING)
    parts.end()
    val fields = DerReader(signed).enter(SEQUENCE)
    if (fields.tag() == VERSION) fields.take(VERSION)
    fields.take(INTEGER)
    // why: the algorithm and the issuer come between the serial number and the validity
    repeat(2) { fields.take(SEQUENCE) }
    val validity = fields.take(SEQUENCE)
    // why: the subject
    fields.take(SEQUENCE)
    return Certificate(signed, algorithm, signature, validity, fields.take(SEQUENCE).also(::requireP256))
}

private fun requireP256(publicKey: ByteArray) = require(publicKey.size == P256_PREFIX.size + P256_POINT_SIZE && P256_PREFIX.indices.all { publicKey[it] == P256_PREFIX[it] }) { "not an uncompressed P-256 public key" }

private fun der(tag: Int, vararg parts: ByteArray): ByteArray {
    val body = parts.fold(ByteArray(0), ByteArray::plus)
    return byteArrayOf(tag.toByte()) + derLength(body.size) + body
}

private fun derLength(size: Int): ByteArray {
    if (size < LONG_LENGTH) return byteArrayOf(size.toByte())
    val digits = generateSequence(size) { it ushr Byte.SIZE_BITS }.takeWhile { it != 0 }.map { it.toByte() }.toList().asReversed()
    return byteArrayOf((LONG_LENGTH or digits.size).toByte()) + digits
}

// why: DER takes the shortest form, and a first bit that is set would make the number negative
private fun derPositive(magnitude: ByteArray): ByteArray {
    val digits = magnitude.dropWhile { it == 0.toByte() }.toByteArray()
    return der(INTEGER, if (digits.isEmpty() || digits[0] < 0) byteArrayOf(0) + digits else digits)
}

private fun derTime(time: Instant): ByteArray {
    val at = time.toLocalDateTime(TimeZone.UTC)
    val rest = listOf(at.month.number, at.day, at.hour, at.minute, at.second).joinToString("", postfix = "Z") { it.toString().padStart(2, '0') }
    val year = at.year.toString()
    return if (at.year > LAST_SHORT_YEAR) der(GENERALIZED_TIME, (year + rest).encodeToByteArray()) else der(UTC_TIME, (year.takeLast(2) + rest).encodeToByteArray())
}

/** Reads the DER values of [bytes] from [at] up to [end] in order; IllegalArgumentException on anything that is not what was asked for. */
private class DerReader(private val bytes: ByteArray, private var at: Int = 0, private val end: Int = bytes.size) {
    fun tag(): Int = octet(at)

    /** The next value, which must have [tag], with its tag and length. */
    fun take(tag: Int): ByteArray {
        val start = at
        skip(tag)
        return bytes.copyOfRange(start, at)
    }

    /** A reader of what is inside the next value, which must have [tag]. */
    fun enter(tag: Int): DerReader {
        val body = skip(tag)
        return DerReader(bytes, body, at)
    }

    /** What is inside the next value, which must have [tag]. */
    fun content(tag: Int): ByteArray {
        val body = skip(tag)
        return bytes.copyOfRange(body, at)
    }

    /** The next value, which must be a time as [derTime] writes it. */
    fun time(): Instant {
        val short = tag() == UTC_TIME
        val text = content(if (short) UTC_TIME else GENERALIZED_TIME).decodeToString()
        // why: RFC 5280 (4.1.2.5.1) puts the two digits of a year below 50 in this century, the others in the last
        val full = if (!short) text else (if (text < "50") "20" else "19") + text
        val (year, month, day, hour, minute, second) = requireNotNull(FULL_TIME.matchEntire(full)) { "a time that is not one" }.destructured
        return Instant.parse("$year-$month-${day}T$hour:$minute:${second}Z")
    }

    fun end() = require(at == end) { "more after the end" }

    /** Moves past the next value and returns where its content starts. */
    private fun skip(tag: Int): Int {
        require(tag() == tag) { "tag ${tag()}, not $tag" }
        val first = octet(at + 1)
        var body = at + 2
        var length = first
        if (first >= LONG_LENGTH) {
            val digits = first - LONG_LENGTH
            // why: no certificate here comes near 16 MB, and four digits could overflow; none is the indefinite form, which DER forbids
            require(digits in 1..3) { "a length of $digits digits" }
            length = (0 until digits).fold(0) { sum, i -> (sum shl Byte.SIZE_BITS) or octet(body + i) }
            require(derLength(length).size == 1 + digits) { "a length that is not the shortest" }
            body += digits
        }
        require(length <= end - body) { "cut short" }
        at = body + length
        return body
    }

    private fun octet(index: Int): Int {
        require(index < end) { "cut short" }
        return bytes[index].toInt() and 0xff
    }
}
