package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

/** Estimates host time minus guest time from a bounded window of low-latency clock exchanges. */
public class ClockEstimator(private val maxRttMillis: Long = 1_000, private val window: Int = 9) {
    private val offsets = ArrayDeque<Long>()

    init {
        require(maxRttMillis >= 0)
        require(window > 0)
    }

    /** The median offset in milliseconds, or null until the first sample passes the RTT bound. */
    public val offsetMillis: Long?
        get() {
            if (offsets.isEmpty()) return null
            val sorted = offsets.sorted()
            val lower = sorted[(sorted.size - 1) / 2]
            val upper = sorted[sorted.size / 2]
            return ((lower.toDouble() + upper) / 2).toLong()
        }

    /** Adds a sample using guest send, host receive, host send and guest receive timestamps, in that order. */
    public fun add(t0: Long, t1: Long, t2: Long, t3: Long) {
        val rtt = (t3.toDouble() - t0) - (t2.toDouble() - t1)
        if (rtt < 0 || rtt > maxRttMillis) return

        val offset = ((t1.toDouble() - t0) + (t2.toDouble() - t3)) / 2
        if (offsets.size == window) offsets.removeFirst()
        offsets.addLast(offset.toLong())
    }
}
