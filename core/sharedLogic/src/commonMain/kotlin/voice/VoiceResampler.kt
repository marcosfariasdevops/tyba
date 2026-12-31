package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// why: the share of the lower rate's band that is kept; what is left is the room the filter needs to fade out before the aliases
private const val KEPT = 0.9

/** How many lobes of the sinc stand on each side of a sample. */
private const val LOBES = 16

/** Turns one channel of sound at [rate] samples a second into [VOICE_SAMPLE_RATE], for a microphone that does not open at that rate. It takes one recording, piece by piece. */
public class VoiceResampler(rate: Int) {
    init {
        require(rate > 0) { "a sample rate of $rate" }
    }

    // why: a sample falls on one of [up] places between two of the input's, so each place has its filter, made once
    private val up = VOICE_SAMPLE_RATE / gcd(rate, VOICE_SAMPLE_RATE)
    private val down = rate / gcd(rate, VOICE_SAMPLE_RATE)
    private val band = min(1.0, VOICE_SAMPLE_RATE.toDouble() / rate) * KEPT
    private val reach = ceil(LOBES / band).toInt()
    private val filters = arrayOfNulls<FloatArray>(up)

    // why: silence before the first sample
    private var held = FloatArray(reach)
    private var at = reach
    private var place = 0

    /** The samples that [sound] completes. The last millisecond or so of it comes out with the next piece. */
    public fun take(sound: FloatArray): FloatArray {
        if (up == down) return sound
        val all = held + sound
        val out = FloatArray((all.size.toLong() * up / down).toInt() + 1)
        var made = 0
        while (at + reach + 1 < all.size) {
            val filter = filters[place] ?: filter(place).also { filters[place] = it }
            var sum = 0f
            for (i in filter.indices) sum += all[at - reach + i] * filter[i]
            out[made++] = sum
            place += down
            at += place / up
            place %= up
        }
        val done = min(at - reach, all.size)
        held = all.copyOfRange(done, all.size)
        at -= done
        return out.copyOf(made)
    }

    /** A windowed sinc (Hann) around the point `place / up` after a sample, whose weights add up to 1. */
    private fun filter(place: Int): FloatArray {
        val weights = DoubleArray(2 * reach + 2) { i ->
            val away = i - reach - place.toDouble() / up
            val window = cos(PI / 2 * min(1.0, abs(away) / (reach + 1)))
            val turn = PI * band * away
            window * window * if (turn == 0.0) 1.0 else sin(turn) / turn
        }
        val sum = weights.sum()
        return FloatArray(weights.size) { (weights[it] / sum).toFloat() }
    }
}

private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
