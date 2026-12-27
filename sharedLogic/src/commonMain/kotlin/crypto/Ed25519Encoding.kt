package io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto

private const val POINT_SIZE = 32
private const val BYTE = 0xff

private fun bigEndian(hex: String) = ByteArray(POINT_SIZE) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

/** The field prime 2^255 - 19, big-endian. */
private val PRIME = bigEndian("7fffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffed")

/** The order of the base point, big-endian. */
private val ORDER = bigEndian("1000000000000000000000000000000014def9dea2f79cd65812631a5cf5d3ed")

/** The y coordinates of the eight points whose order divides 8, big-endian. */
private val SMALL_ORDER = listOf(
    "0000000000000000000000000000000000000000000000000000000000000000",
    "0000000000000000000000000000000000000000000000000000000000000001",
    "7fffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffec",
    "05fc536d880238b13933c6d305acdfd5f098eff289f4c345b027b2c28f95e826",
    "7a03ac9277fdc74ec6cc392cfa53202a0f67100d760b3cba4fd84d3d706a17c7",
).map(::bigEndian)

private fun lessThan(a: ByteArray, b: ByteArray): Boolean {
    val i = a.indices.firstOrNull { a[it] != b[it] } ?: return false
    return (a[i].toInt() and BYTE) < (b[i].toInt() and BYTE)
}

/** The y coordinate of a point's encoding, big-endian, without the sign of x its top bit holds. */
private fun yOf(point: ByteArray) = point.reversedArray().also { it[0] = (it[0].toInt() and 0x7f).toByte() }

/**
 * True when [signature] and [publicKey] have the only encoding Bouncy Castle accepts: a reduced scalar and reduced points (RFC 8032), and a
 * key that is not one of the points of small order, under which a signature holds for messages nobody signed.
 */
// why: verifiers differ in what they let through here, and a repository key or an extension signature must not be valid on one platform only
internal fun strictEd25519(signature: ByteArray, publicKey: ByteArray): Boolean {
    if (signature.size != ED25519_SIGNATURE_SIZE || publicKey.size != ED25519_PUBLIC_KEY_SIZE) return false
    val commitment = yOf(signature.copyOf(POINT_SIZE))
    val scalar = signature.copyOfRange(POINT_SIZE, ED25519_SIGNATURE_SIZE).reversedArray()
    val key = yOf(publicKey)
    return lessThan(commitment, PRIME) && lessThan(scalar, ORDER) && lessThan(key, PRIME) && SMALL_ORDER.none(key::contentEquals)
}
