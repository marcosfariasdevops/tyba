package io.gitlab.marcosfariasdev.tyba.player

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/** A stream of [size] bytes (byte i is i % 128) of which only [cached] is held. */
private class HeldSpans(override val size: Long, private val cached: LongRange) : CachedSpans {
    val reads = mutableListOf<Pair<Long, Int>>()

    override fun cachedLength(position: Long, length: Long): Long = if (position in cached) minOf(length, cached.last - position + 1) else -length

    override fun read(position: Long, length: Int, buffer: ByteArray, offset: Int): Int {
        reads += position to length
        for (i in 0 until length) buffer[offset + i] = ((position + i) % 128).toByte()
        return length
    }
}

class CachedBytesTest {
    private val spans = HeldSpans(1_000, 100L..199L)
    private val bytes = CachedBytes(spans)

    @Test fun aCacheMissEndsTheStreamWithoutAnyRead() {
        assertEquals(-1, bytes.readAt(500, ByteArray(10), 0, 10))
        assertEquals(emptyList(), spans.reads)
    }

    @Test fun aHitGivesTheCachedBytes() {
        val buffer = ByteArray(8)
        assertEquals(4, bytes.readAt(110, buffer, 2, 4))
        assertContentEquals(byteArrayOf(0, 0, 110, 111, 112, 113, 0, 0), buffer)
    }

    @Test fun aReadStopsWhereTheCachedSpanEnds() {
        assertEquals(10, bytes.readAt(190, ByteArray(50), 0, 50))
        assertEquals(listOf(190L to 10), spans.reads)
    }

    @Test fun theSizeIsTheStreamsAndAnEmptyReadIsZero() {
        assertEquals(1_000, bytes.size)
        assertEquals(0, bytes.readAt(110, ByteArray(0), 0, 0))
    }
}

class JoinedSpansTest {
    private val init = HeldSpans(1_000, 0L..999L)
    private val media = HeldSpans(10_000, 2_000L..2_499L)
    private val joined = CachedBytes(JoinedSpans(listOf(SpanPart(init, 100, 50), SpanPart(media, 2_000, -1))))

    @Test fun theInitComesFirstAndAReadStopsAtItsEnd() {
        val buffer = ByteArray(100)
        assertEquals(50, joined.readAt(0, buffer, 0, 100))
        assertEquals(100, buffer[0].toInt())
        assertEquals(listOf(100L to 50), init.reads)
    }

    @Test fun theMediaFollowsAtTheInitsLength() {
        val buffer = ByteArray(10)
        assertEquals(10, joined.readAt(50, buffer, 0, 10))
        assertEquals(listOf(2_000L to 10), media.reads)
        assertEquals(10, joined.readAt(540, buffer, 0, 20))
        assertEquals(-1, joined.readAt(550, buffer, 0, 10))
    }

    @Test fun aJoinedStreamHasNoKnownSizeAndEndsAfterABoundedLastPart() {
        assertEquals(-1, joined.size)
        val bounded = CachedBytes(JoinedSpans(listOf(SpanPart(init, 0, 10))))
        assertEquals(-1, bounded.readAt(10, ByteArray(4), 0, 4))
    }
}
