package io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto

private const val BLOCK_BYTES = 128
private const val BLOCK_WORDS = 16
private const val STATE_WORDS = 8
private const val ROUNDS = 12
internal const val BLAKE2B_MAX_BYTES = 64

// why: RFC 7693's parameter block for a digest without a key: fanout 1, depth 1, and the output's length in the lowest byte
private const val PARAMETERS = 0x01010000L

private val IV = longArrayOf(
    0x6a09e667f3bcc908uL.toLong(),
    0xbb67ae8584caa73buL.toLong(),
    0x3c6ef372fe94f82buL.toLong(),
    0xa54ff53a5f1d36f1uL.toLong(),
    0x510e527fade682d1uL.toLong(),
    0x9b05688c2b3e6c1fuL.toLong(),
    0x1f83d9abfb41bd6buL.toLong(),
    0x5be0cd19137e2179uL.toLong(),
)

private val SIGMA = arrayOf(
    intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
    intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
    intArrayOf(11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4),
    intArrayOf(7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8),
    intArrayOf(9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13),
    intArrayOf(2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9),
    intArrayOf(12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11),
    intArrayOf(13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10),
    intArrayOf(6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5),
    intArrayOf(10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0),
)

/** BLAKE2b (RFC 7693) of [input] to [size] bytes, 1 to 64, without a key. */
internal fun blake2b(input: ByteArray, size: Int): ByteArray {
    require(size in 1..BLAKE2B_MAX_BYTES) { "a BLAKE2b digest has 1 to $BLAKE2B_MAX_BYTES bytes, not $size" }
    val state = IV.copyOf().also { it[0] = it[0] xor PARAMETERS xor size.toLong() }
    val words = LongArray(BLOCK_WORDS)
    var start = 0
    // why: the last block is marked, so a message that fills its blocks exactly keeps the last one back for the end
    while (input.size - start > BLOCK_BYTES) {
        for (i in words.indices) words[i] = input.longLe(start + i * Long.SIZE_BYTES)
        start += BLOCK_BYTES
        compress(state, words, start.toLong(), last = false)
    }
    val rest = ByteArray(BLOCK_BYTES).also { input.copyInto(it, 0, start) }
    for (i in words.indices) words[i] = rest.longLe(i * Long.SIZE_BYTES)
    compress(state, words, input.size.toLong(), last = true)
    rest.fill(0)
    words.fill(0)
    return ByteArray(state.size * Long.SIZE_BYTES).also { out -> state.forEachIndexed { i, word -> out.putLongLe(i * Long.SIZE_BYTES, word) } }.copyOf(size)
}

private fun compress(state: LongArray, words: LongArray, counter: Long, last: Boolean) {
    val v = state.copyOf(BLOCK_WORDS)
    IV.copyInto(v, STATE_WORDS)
    v[12] = v[12] xor counter
    if (last) v[14] = v[14].inv()
    repeat(ROUNDS) { round ->
        val s = SIGMA[round % SIGMA.size]
        // why: the four columns, then the four diagonals
        for (i in 0..3) mix(v, i, i + 4, i + 8, i + 12, words[s[2 * i]], words[s[2 * i + 1]])
        for (i in 0..3) mix(v, i, 4 + (i + 1) % 4, 8 + (i + 2) % 4, 12 + (i + 3) % 4, words[s[8 + 2 * i]], words[s[9 + 2 * i]])
    }
    for (i in state.indices) state[i] = state[i] xor v[i] xor v[i + STATE_WORDS]
}

private fun mix(v: LongArray, a: Int, b: Int, c: Int, d: Int, x: Long, y: Long) {
    v[a] = v[a] + v[b] + x
    v[d] = (v[d] xor v[a]).rotateRight(32)
    v[c] += v[d]
    v[b] = (v[b] xor v[c]).rotateRight(24)
    v[a] = v[a] + v[b] + y
    v[d] = (v[d] xor v[a]).rotateRight(16)
    v[c] += v[d]
    v[b] = (v[b] xor v[c]).rotateRight(63)
}

/** The little-endian word at [at]. */
internal fun ByteArray.longLe(at: Int): Long {
    var word = 0L
    for (i in Long.SIZE_BYTES - 1 downTo 0) word = (word shl Byte.SIZE_BITS) or (this[at + i].toLong() and 0xff)
    return word
}

/** Writes [word] at [at], little-endian. */
internal fun ByteArray.putLongLe(at: Int, word: Long) {
    for (i in 0 until Long.SIZE_BYTES) this[at + i] = (word ushr (i * Byte.SIZE_BITS)).toByte()
}
