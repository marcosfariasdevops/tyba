package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

/** A [Microphone] that hears [sounds], one a read, and then nothing. With [lost] it fails after them. */
public class FakeMicrophone(vararg sounds: FloatArray, private val lost: Boolean = false) : Microphone {
    private val left = ArrayDeque(sounds.asList())

    /** Whether the recording let go of it. */
    public var closed: Boolean = false
        private set

    override fun read(): FloatArray = left.removeFirstOrNull() ?: if (lost) throw MicrophoneFailedException("unplugged") else FloatArray(0)

    override fun close() {
        closed = true
    }
}
