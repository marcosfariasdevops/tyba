package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.yield
import kotlin.concurrent.Volatile

private const val STEP = 256L * 1024
private const val PATTERN = 251

/** One file at a [FakeTelegram], of any [size]: its bytes come from their position ([byteAt]), so none is kept. What arrived stays between runs. */
public class FakeTelegramFile(public val size: Long) {
    /** The parts on the device, apart from each other. */
    private val parts = MutableStateFlow(emptyList<LongRange>())

    /** False while nothing arrives, as with a lost connection. */
    public val online: MutableStateFlow<Boolean> = MutableStateFlow(true)

    /** What the next fetches are refused with, in order. */
    public val refusals: MutableList<TelegramRefusal> = copyOnWriteList()

    /** After how many bytes the next fetches break off, in order. */
    public val breaks: MutableList<Long> = copyOnWriteList()

    /** What was asked for, in order. */
    public val fetches: MutableList<LongRange> = copyOnWriteList()

    /** How often a run looked it up. */
    public val lookups: MutableStateFlow<Int> = MutableStateFlow(0)

    public val stops: MutableStateFlow<Int> = MutableStateFlow(0)
    public val deletes: MutableStateFlow<Int> = MutableStateFlow(0)

    /** How many bytes are on the device. */
    public val kept: Long get() = parts.value.sumOf { it.last - it.first + 1 }

    /** What it holds, when not the pattern of [byteAt]. */
    @Volatile public var content: ByteArray? = null

    /** The next request is refused, as when what names the file expired; a new lookup helps. */
    public fun expire(): Unit = expired.update { it + 1 }

    /** What is here goes from the device unnoticed, as when a cut takes a file in parts: it still counts as ready until a read fails. It happens [times] times. */
    public fun lose(times: Int = 1) {
        lost.value = times
    }

    private val expired = MutableStateFlow(0)
    private val lost = MutableStateFlow(0)

    internal fun inRun(): TelegramFile {
        lookups.update { it + 1 }
        return InRun(expired.value)
    }

    private inner class InRun(private val age: Int) : TelegramFile {
        override val size: Long get() = this@FakeTelegramFile.size
        override val arrived: Flow<Long> = parts.map { all -> all.sumOf { it.last - it.first + 1 } }

        private fun ask() {
            if (expired.value != age) throw TelegramException(TelegramRefusal.Other, 400, "FILE_REFERENCE_EXPIRED")
        }

        override suspend fun ready(position: Long): Long {
            ask()
            return parts.value.firstOrNull { position in it }?.let { it.last - position + 1 } ?: 0
        }

        override suspend fun read(position: Long, count: Int): ByteArray {
            check(ready(position) >= count) { "not ready" }
            if (lost.value > 0) {
                lost.update { it - 1 }
                parts.value = emptyList()
                throw TelegramException(TelegramRefusal.Other, 400)
            }
            val all = content ?: return ByteArray(count) { byteAt(position + it) }
            return all.copyOfRange(position.toInt(), position.toInt() + count)
        }

        override suspend fun fetch(range: LongRange) {
            ask()
            fetches += range
            refusals.removeFirstOrNull()?.let { throw TelegramException(it) }
            // why: what is here is not fetched again
            val missing = range.first + ready(range.first)..range.last
            val end = breaks.removeFirstOrNull()?.let { missing.first + it }
            for (from in missing step STEP) {
                if (end != null && from >= end) throw TelegramException(TelegramRefusal.Other, 400)
                online.first { it }
                arrive(from..minOf(from + STEP - 1, range.last))
                // why: another fetch or a stop may take its place in the middle
                yield()
            }
        }

        override suspend fun delete() {
            ask()
            parts.value = emptyList()
            deletes.update { it + 1 }
        }

        override suspend fun stop() = stops.update { it + 1 }
    }

    private fun arrive(part: LongRange) = parts.update { all ->
        val (touching, apart) = all.partition { it.first <= part.last + 1 && part.first <= it.last + 1 }
        val joined = touching + listOf(part)
        apart + listOf(joined.minOf { it.first }..joined.maxOf { it.last })
    }

    public companion object {
        /** The byte every file has at [position]. */
        public fun byteAt(position: Long): Byte = (position % PATTERN).toByte()
    }
}
