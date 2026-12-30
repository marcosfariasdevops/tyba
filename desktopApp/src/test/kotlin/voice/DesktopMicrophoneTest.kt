package io.gitlab.marcosfariasdev.tyba.desktop.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneFailedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneNotAllowedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.NoMicrophoneException
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.TargetDataLine
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A sound card's line that holds [samples], or refuses to open. */
private class Card(vararg samples: Short, private val refusal: Exception? = null) {
    private val left = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply { samples.forEach(::putShort) }.flip()
    var open = false
    var started = false
    var closed = false

    val line = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(TargetDataLine::class.java)) { _, method, args ->
        when (method.name) {
            "open" -> {
                refusal?.let { throw it }
                open = true
            }

            "start" -> started = true

            "isOpen" -> open

            "available" -> left.remaining()

            "read" -> (args[2] as Int).also { left.get(args[0] as ByteArray, args[1] as Int, it) }

            "stop" -> Unit

            "close" -> {
                open = false
                closed = true
            }

            else -> error(method.name)
        }
    } as TargetDataLine
}

class DesktopMicrophoneTest {
    private val yes = { true }

    @Test
    fun aCardThatRecordsAsAskedGivesItsSamples() {
        val card = Card(0, 16_384, -32_768)
        val microphone = openDesktopMicrophone(yes) { card.line }
        assertTrue(card.started)
        assertContentEquals(floatArrayOf(0f, 0.5f, -1f), microphone.read())
        assertEquals(0, microphone.read().size)
        microphone.close()
        assertTrue(card.closed)
    }

    @Test
    fun aStereoCardAtItsOwnRateIsMixedAndResampled() {
        val second = ShortArray(2 * 48_000) { if (it % 2 == 0) 16_384 else 0 }
        val asked = mutableListOf<AudioFormat>()
        val heard = openDesktopMicrophone(yes) { format ->
            asked += format
            Card(*second).line.takeIf { format.channels == 2 }
        }.read()
        assertEquals(48_000f, asked.last().sampleRate)
        assertTrue(heard.size in 15_900..16_000, "${heard.size} samples")
        assertTrue(heard.drop(100).all { abs(it - 0.25f) < 0.001f })
    }

    @Test
    fun aRefusedFormatIsClosedAndTheNextOneTried() {
        val refusing = Card(refusal = IllegalArgumentException("format"))
        val working = Card(0)
        openDesktopMicrophone(yes) { if (it.sampleRate == 16_000f) refusing.line else working.line }
        assertTrue(refusing.closed)
        assertTrue(working.open)
    }

    @Test
    fun aComputerWithoutAMicrophoneIsToldFromOneThatIsBusy() {
        assertFailsWith<NoMicrophoneException> { openDesktopMicrophone(yes) { null } }
        val busy = LineUnavailableException("busy")
        val failed = assertFailsWith<MicrophoneFailedException> { openDesktopMicrophone(yes) { Card(refusal = busy).line } }
        assertEquals(busy, failed.cause)
    }

    @Test
    fun aRefusedPermissionOpensNothing() {
        assertFailsWith<MicrophoneNotAllowedException> { openDesktopMicrophone({ false }) { error("opened") } }
    }

    @Test
    fun aNoToTheQuestionThatOpeningAskedEndsTheRecording() {
        var answer: Boolean? = null
        val microphone = openDesktopMicrophone({ answer }) { Card(0, 0).line }
        assertEquals(2, microphone.read().size)
        answer = false
        assertFailsWith<MicrophoneNotAllowedException> { microphone.read() }
    }

    @Test
    fun aLineTheSystemClosedIsAFailure() {
        val card = Card(0)
        val microphone = openDesktopMicrophone(yes) { card.line }
        card.open = false
        assertFailsWith<MicrophoneFailedException> { microphone.read() }
        assertFalse(card.open)
    }
}
