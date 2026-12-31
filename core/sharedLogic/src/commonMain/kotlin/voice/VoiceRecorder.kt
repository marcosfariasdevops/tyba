package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** How many samples a second [VoiceRecorder] gives. */
public const val VOICE_SAMPLE_RATE: Int = 16_000

/** Records the person's voice with the device's microphone. */
public interface VoiceRecorder {
    /**
     * What the microphone hears, piece by piece: one channel, [VOICE_SAMPLE_RATE] samples a second, each from -1 to 1. Each collection opens the
     * microphone, and has let go of it when it ends, cancelled or not. It asks for no permission. It ends by itself only with a [RecordingException].
     */
    public fun record(): Flow<FloatArray>
}

/** Why a recording ended by itself. */
public sealed class RecordingException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The person has not allowed the app to use the microphone: not asked yet, refused, or turned off in the system's settings. */
public class MicrophoneNotAllowedException : RecordingException("The app may not use the microphone")

/** The device has no microphone. */
public class NoMicrophoneException : RecordingException("The device has no microphone")

/** The microphone did not open, or stopped while it recorded. */
public class MicrophoneFailedException(message: String, cause: Throwable? = null) : RecordingException(message, cause)

/** A microphone that is open and records until it is closed. */
public interface Microphone : AutoCloseable {
    /** What it heard since the last call, as [VoiceRecorder.record] gives it, or nothing. It does not wait for more; it throws a [RecordingException] once it is lost. */
    public fun read(): FloatArray
}

private val READ_EVERY = 50.milliseconds

// why: a Bluetooth headset takes a second or two to begin, and a microphone that is taken away may only stop giving sound
private val SILENT_FOR = 5.seconds

/** The [VoiceRecorder] over a system's own microphone: [open] opens it or throws a [RecordingException], and runs on [io] like every read. */
public class MicrophoneRecorder(private val io: CoroutineDispatcher, private val open: () -> Microphone) : VoiceRecorder {
    override fun record(): Flow<FloatArray> = flow {
        open().use { microphone ->
            var waited = Duration.ZERO
            while (true) {
                val heard = microphone.read()
                if (heard.isNotEmpty()) {
                    waited = Duration.ZERO
                    // why: a system's conversion, or the filter of VoiceResampler, may go a little past full scale
                    for (i in heard.indices) heard[i] = heard[i].coerceIn(-1f, 1f)
                    emit(heard)
                } else if (waited >= SILENT_FOR) {
                    throw MicrophoneFailedException("The microphone gave no sound for $SILENT_FOR")
                }
                delay(READ_EVERY)
                waited += READ_EVERY
            }
        }
    }
        // why: a failure waits its turn, or it would drop what was heard before it and not yet collected
        .map { Result.success(it) }
        .catch { emit(Result.failure(it)) }
        // why: the system throws away what is not read in time, so a slow collector must not hold up the reads
        .buffer(Channel.UNLIMITED)
        .flowOn(io)
        .map { it.getOrThrow() }
}
