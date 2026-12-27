package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import okio.IOException

/** An [ArrivingFile] of [bytes] that has only what [arrive] gave it; a read elsewhere waits for it, or fails once [fail] was called. */
public class FakeArrivingFile(private val bytes: ByteArray) : ArrivingFile {
    private data class Arrived(val ranges: List<LongRange> = emptyList(), val failed: Boolean = false)

    private val arrived = MutableStateFlow(Arrived())
    private val _opened = MutableStateFlow(emptyList<LongRange>())
    private val _reading = MutableStateFlow(0)

    /** The ranges asked for, in order. */
    public val opened: StateFlow<List<LongRange>> = _opened

    /** How many readers are open. */
    public val reading: StateFlow<Int> = _reading

    override val size: Long get() = bytes.size.toLong()

    public fun arrive(range: LongRange = 0 until size): Unit = arrived.update { it.copy(ranges = it.ranges + listOf(range)) }

    public fun fail(): Unit = arrived.update { it.copy(failed = true) }

    override suspend fun open(range: LongRange): ArrivingReader {
        _opened.update { it + listOf(range) }
        if (arrived.value.failed) throw IOException("the file is gone")
        _reading.update { it + 1 }
        return Reader()
    }

    private inner class Reader : ArrivingReader {
        override suspend fun read(position: Long, into: ByteArray): Int {
            val now = arrived.first { state -> state.failed || state.ranges.any { position in it } }
            val here = now.ranges.firstOrNull { position in it } ?: throw IOException("the file is gone")
            val count = minOf(into.size.toLong(), here.last - position + 1).toInt()
            bytes.copyInto(into, 0, position.toInt(), position.toInt() + count)
            return count
        }

        override fun close(): Unit = _reading.update { it - 1 }
    }
}
