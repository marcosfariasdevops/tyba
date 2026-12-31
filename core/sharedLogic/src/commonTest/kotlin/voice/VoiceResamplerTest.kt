package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class VoiceResamplerTest {
    /** One second of a tone. */
    private fun tone(hertz: Double, rate: Int) = FloatArray(rate) { (0.5 * sin(2 * PI * hertz * it / rate)).toFloat() }

    /** The middle, away from the silence before the first sample. */
    private fun FloatArray.settled() = copyOfRange(1_000, 15_000)

    @Test fun aVoiceKeepsItsPitchLevelAndPlace() {
        for (rate in listOf(8_000, 22_050, 44_100, 48_000, 96_000)) {
            val heard = VoiceResampler(rate).take(tone(440.0, rate))
            val meant = tone(440.0, VOICE_SAMPLE_RATE)
            assertTrue(heard.size in 15_950..VOICE_SAMPLE_RATE, "$rate gave ${heard.size} samples")
            val off = heard.settled().zip(meant.settled()) { a, b -> abs(a - b) }.max()
            assertTrue(off < 0.005f, "$rate is off by $off")
        }
    }

    @Test fun whatIsTooHighForTheNewRateIsGoneAndNotFoldedIntoTheVoice() {
        for (rate in listOf(44_100, 48_000)) {
            for (hertz in listOf(9_000.0, 12_000.0, 15_600.0)) {
                val loudest = VoiceResampler(rate).take(tone(hertz, rate)).settled().maxOf(::abs)
                assertTrue(loudest < 0.005f, "$hertz Hz at $rate left $loudest")
            }
        }
    }

    @Test fun thePiecesMakeNoDifference() {
        val sound = tone(300.0, 44_100)
        val pieces = VoiceResampler(44_100)
        val sizes = listOf(1, 0, 441, 7, 3_000, 64)
        var from = 0
        var heard = FloatArray(0)
        var turn = 0
        while (from < sound.size) {
            val to = minOf(sound.size, from + sizes[turn++ % sizes.size])
            heard += pieces.take(sound.copyOfRange(from, to))
            from = to
        }
        assertContentEquals(VoiceResampler(44_100).take(sound), heard)
    }

    @Test fun theRightRateIsLeftAlone() {
        val sound = tone(440.0, VOICE_SAMPLE_RATE)
        assertContentEquals(sound, VoiceResampler(VOICE_SAMPLE_RATE).take(sound))
    }

    @Test fun aRateOfNothingIsRefused() {
        assertEquals("a sample rate of 0", assertFailsWith<IllegalArgumentException> { VoiceResampler(0) }.message)
    }
}
