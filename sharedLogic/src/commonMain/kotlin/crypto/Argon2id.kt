package io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto

import okio.Buffer

private const val VERSION = 0x13
private const val TYPE_ID = 2
private const val SLICES = 4
private const val BLOCK_WORDS = 128
private const val BLOCK_BYTES = 1024
private const val HALF_DIGEST = 32
private const val PAIRS = 8
private const val COUNTER = 6
private const val LOW_WORD = 0xffffffffL

/** What an Argon2id key costs: [iterations] passes over [memoryKiB] of memory, filled in [lanes]. */
internal class Argon2Cost(val iterations: Int, val memoryKiB: Int, val lanes: Int) {
    init {
        require(iterations > 0 && lanes > 0 && memoryKiB >= 2 * SLICES * lanes) { "iterations $iterations, memory $memoryKiB KiB, lanes $lanes" }
    }
}

/**
 * Argon2id version 1.3 (RFC 9106) of [password] and [salt] to [size] bytes, for a platform with no implementation of its own that takes several lanes.
 * The lanes are filled one after the other: they are part of the result, not of how it is computed.
 */
internal fun argon2id(password: ByteArray, salt: ByteArray, cost: Argon2Cost, size: Int): ByteArray {
    require(size > 0) { "a key has at least 1 byte, not $size" }
    val fields = Buffer().writeIntLe(cost.lanes).writeIntLe(size).writeIntLe(cost.memoryKiB).writeIntLe(cost.iterations).writeIntLe(VERSION).writeIntLe(TYPE_ID)
        .writeIntLe(password.size).readByteArray()
    // why: neither a secret nor associated data
    val rest = Buffer().writeIntLe(salt.size).write(salt).writeIntLe(0).writeIntLe(0).readByteArray()
    // why: one array of the exact size, so no copy of the password stays behind in a buffer
    val seed = ByteArray(fields.size + password.size + rest.size)
    val memory = Argon2Memory(cost)
    return try {
        fields.copyInto(seed)
        password.copyInto(seed, fields.size)
        rest.copyInto(seed, fields.size + password.size)
        longDigest(memory.fill(blake2b(seed, BLAKE2B_MAX_BYTES)), size)
    } finally {
        seed.fill(0)
        memory.clear()
    }
}

/** RFC 9106's H': a BLAKE2b digest of any [size]. */
private fun longDigest(input: ByteArray, size: Int): ByteArray {
    val sized = Buffer().writeIntLe(size).write(input).readByteArray()
    if (size <= BLAKE2B_MAX_BYTES) return blake2b(sized, size)
    val out = Buffer()
    var digest = blake2b(sized, BLAKE2B_MAX_BYTES)
    var left = size
    while (left > BLAKE2B_MAX_BYTES) {
        out.write(digest, 0, HALF_DIGEST)
        left -= HALF_DIGEST
        digest = blake2b(digest, minOf(left, BLAKE2B_MAX_BYTES))
    }
    return out.write(digest).readByteArray()
}

/** The memory of one derivation: [Argon2Cost.lanes] rows of blocks, one after the other in one array. */
private class Argon2Memory(private val cost: Argon2Cost) {
    private val segment = cost.memoryKiB / (SLICES * cost.lanes)
    private val row = segment * SLICES
    private val words = LongArray(row * cost.lanes * BLOCK_WORDS)
    private val mixer = BlockMixer()

    /** Fills the memory from [seed] and returns the XOR of the last block of each lane. */
    fun fill(seed: ByteArray): ByteArray {
        for (lane in 0 until cost.lanes) {
            for (column in 0..1) {
                val block = longDigest(Buffer().write(seed).writeIntLe(column).writeIntLe(lane).readByteArray(), BLOCK_BYTES)
                for (i in 0 until BLOCK_WORDS) words[at(lane, column) + i] = block.longLe(i * Long.SIZE_BYTES)
            }
        }
        for (pass in 0 until cost.iterations) {
            for (slice in 0 until SLICES) {
                for (lane in 0 until cost.lanes) fillSegment(pass, slice, lane)
            }
        }
        val last = LongArray(BLOCK_WORDS)
        for (lane in 0 until cost.lanes) for (i in last.indices) last[i] = last[i] xor words[at(lane, row - 1) + i]
        return ByteArray(BLOCK_BYTES).also { out -> last.forEachIndexed { i, word -> out.putLongLe(i * Long.SIZE_BYTES, word) } }
    }

    fun clear() = words.fill(0)

    private fun at(lane: Int, column: Int) = (lane * row + column) * BLOCK_WORDS

    private fun fillSegment(pass: Int, slice: Int, lane: Int) {
        // why: Argon2id picks its blocks without looking at the password for the first half of the first pass, and by the memory's content after it
        val picks = if (pass == 0 && slice < SLICES / 2) FixedPicks(lane, slice) else null
        for (index in (if (pass == 0 && slice == 0) 2 else 0) until segment) {
            val column = slice * segment + index
            val previous = at(lane, if (column == 0) row - 1 else column - 1)
            val pick = picks?.get(index) ?: words[previous]
            mixer.mix(words, previous, words, reference(pick, pass, slice, lane, index), words, at(lane, column), keep = pass > 0)
        }
    }

    /** Where the block that [pick] names starts, among those already filled that this position may read. */
    private fun reference(pick: Long, pass: Int, slice: Int, lane: Int, index: Int): Int {
        val other = if (pass == 0 && slice == 0) lane else ((pick ushr Int.SIZE_BITS) % cost.lanes).toInt()
        val filled = if (pass == 0) slice * segment else row - segment
        // why: another lane's current segment is off limits, and its last finished block is too while this segment's first block is made
        val area = if (other == lane) {
            filled + index - 1
        } else if (index == 0) {
            filled - 1
        } else {
            filled
        }
        val low = pick and LOW_WORD
        val back = (area * ((low * low) ushr Int.SIZE_BITS)) ushr Int.SIZE_BITS
        val oldest = if (pass == 0) 0 else (slice + 1) * segment
        return at(other, ((oldest + area - 1 - back) % row).toInt())
    }

    /** The picks of a segment of the first pass that do not depend on the password, made 128 at a time. */
    private inner class FixedPicks(lane: Int, slice: Int) {
        // why: the pass, which is the first, then the counter of the picks made so far
        private val input = longArrayOf(0, lane.toLong(), slice.toLong(), (row * cost.lanes).toLong(), cost.iterations.toLong(), TYPE_ID.toLong(), 0).copyOf(BLOCK_WORDS)
        private val zero = LongArray(BLOCK_WORDS)
        private val picks = LongArray(BLOCK_WORDS)

        operator fun get(index: Int): Long {
            if (input[COUNTER] != index / BLOCK_WORDS + 1L) {
                input[COUNTER]++
                mixer.mix(zero, 0, input, 0, picks, 0, keep = false)
                mixer.mix(zero, 0, picks, 0, picks, 0, keep = false)
            }
            return picks[index % BLOCK_WORDS]
        }
    }
}

/** RFC 9106's compression function G, with its scratch space. */
private class BlockMixer {
    private val sum = LongArray(BLOCK_WORDS)
    private val v = LongArray(BLOCK_WORDS)

    /** Mixes the block of [x] at [xAt] with the one of [y] at [yAt] into [out] at [outAt]; with [keep], what is there goes into the result. */
    fun mix(x: LongArray, xAt: Int, y: LongArray, yAt: Int, out: LongArray, outAt: Int, keep: Boolean) {
        for (i in 0 until BLOCK_WORDS) sum[i] = x[xAt + i] xor y[yAt + i]
        sum.copyInto(v)
        // why: a block is 8 by 8 pairs of words, permuted by rows and then by columns
        for (i in 0 until PAIRS) permute(i * 2 * PAIRS, 2)
        for (i in 0 until PAIRS) permute(i * 2, 2 * PAIRS)
        if (keep) {
            for (i in 0 until BLOCK_WORDS) out[outAt + i] = out[outAt + i] xor sum[i] xor v[i]
        } else {
            for (i in 0 until BLOCK_WORDS) out[outAt + i] = sum[i] xor v[i]
        }
    }

    /** BLAKE2b's round over 8 pairs of words: the first at [at], each [step] after the one before. */
    private fun permute(at: Int, step: Int) {
        val b = at + 2 * step
        val c = at + 4 * step
        val d = at + 6 * step
        quarter(at, b, c, d)
        quarter(at + 1, b + 1, c + 1, d + 1)
        quarter(at + step, b + step, c + step, d + step)
        quarter(at + step + 1, b + step + 1, c + step + 1, d + step + 1)
        quarter(at, b + 1, c + step, d + step + 1)
        quarter(at + 1, b + step, c + step + 1, d)
        quarter(at + step, b + step + 1, c, d + 1)
        quarter(at + step + 1, b, c + 1, d + step)
    }

    private fun quarter(ai: Int, bi: Int, ci: Int, di: Int) {
        var a = v[ai]
        var b = v[bi]
        var c = v[ci]
        var d = v[di]
        a = add(a, b)
        d = (d xor a).rotateRight(32)
        c = add(c, d)
        b = (b xor c).rotateRight(24)
        a = add(a, b)
        d = (d xor a).rotateRight(16)
        c = add(c, d)
        b = (b xor c).rotateRight(63)
        v[ai] = a
        v[bi] = b
        v[ci] = c
        v[di] = d
    }

    // why: the product of the low halves is what makes Argon2 slower than BLAKE2b on made-to-measure hardware
    private fun add(a: Long, b: Long): Long = a + b + 2 * (a and LOW_WORD) * (b and LOW_WORD)
}
