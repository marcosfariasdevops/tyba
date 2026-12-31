package io.gitlab.marcosfariasdev.tyba.desktop.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.Microphone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneFailedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.MicrophoneNotAllowedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.NoMicrophoneException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VOICE_SAMPLE_RATE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceResampler
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.TargetDataLine

private const val SAMPLE_BITS = 16
private const val FULL_SCALE = 32_768f

private fun pcm(rate: Int, channels: Int) = AudioFormat(rate.toFloat(), SAMPLE_BITS, channels, true, false)

// why: what the recording needs comes first, then what sound cards that convert nothing themselves offer
private val FORMATS = listOf(pcm(VOICE_SAMPLE_RATE, 1), pcm(48_000, 1), pcm(48_000, 2), pcm(44_100, 1), pcm(44_100, 2))

/** The system's own choice of a microphone that records in [format], or null when none does. */
private fun systemLine(format: AudioFormat): TargetDataLine? {
    val info = DataLine.Info(TargetDataLine::class.java, format)
    return if (AudioSystem.isLineSupported(info)) AudioSystem.getLine(info) as TargetDataLine else null
}

/** Opens the microphone of the desktop's sound system. [allowed] is what the system says of its permission, null while the person was not asked. */
internal fun openDesktopMicrophone(allowed: () -> Boolean? = microphonePermission(), line: (AudioFormat) -> TargetDataLine? = ::systemLine): Microphone {
    if (allowed() == false) throw MicrophoneNotAllowedException()
    var refused: Exception? = null
    for (format in FORMATS) {
        try {
            line(format)?.let { return LineMicrophone(it.started(format), format, allowed) }
        } catch (e: LineUnavailableException) {
            refused = e
        } catch (e: IllegalArgumentException) {
            // why: a card can be unplugged, or turn out to refuse the format, after it said it has it
            refused = e
        }
    }
    throw refused?.let { MicrophoneFailedException("The microphone did not open", it) } ?: NoMicrophoneException()
}

private fun TargetDataLine.started(format: AudioFormat): TargetDataLine {
    var started = false
    try {
        // why: room for a second of sound, so a busy moment loses none
        open(format, format.frameRate.toInt() * format.frameSize)
        start()
        started = true
    } finally {
        if (!started) close()
    }
    return this
}

private class LineMicrophone(private val line: TargetDataLine, private val format: AudioFormat, private val allowed: () -> Boolean?) : Microphone {
    private val resampler = VoiceResampler(format.sampleRate.toInt())
    private var answered = false

    override fun read(): FloatArray {
        // why: macOS asks when the microphone opens and gives silence until the answer, and after a no
        if (!answered) {
            val answer = allowed()
            if (answer == false) throw MicrophoneNotAllowedException()
            answered = answer == true
        }
        if (!line.isOpen) throw MicrophoneFailedException("The microphone closed")
        val bytes = ByteArray(line.available().let { it - it % format.frameSize })
        val read = line.read(bytes, 0, bytes.size)
        return resampler.take(mono(bytes, read))
    }

    private fun mono(bytes: ByteArray, size: Int): FloatArray {
        val samples = ByteBuffer.wrap(bytes, 0, size).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(samples.remaining() / format.channels) {
            var sum = 0f
            repeat(format.channels) { sum += samples.get() / FULL_SCALE }
            sum / format.channels
        }
    }

    override fun close() {
        line.stop()
        line.close()
    }
}
