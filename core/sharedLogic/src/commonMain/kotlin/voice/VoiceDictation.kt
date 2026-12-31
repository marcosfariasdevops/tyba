package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.sqrt

/** Writes down what the microphone hears, with the files of [models]. */
internal class VoiceDictation(private val models: VoiceModels, private val recognizer: SpeechRecognizer, private val recorder: VoiceRecorder) {
    /**
     * Listens in [language], one of [model]'s, until [stop] completes, and returns once what was heard by then is written down. [onLevel] gets how loud
     * each piece of sound is, from 0 to 1, the first one as soon as the microphone is open; [onText] gets all the text so far. Fails with a
     * [RecordingException], after the text of what was heard before it, or with a [SpeechException].
     */
    suspend fun listen(model: VoiceModel, language: String, stop: Job, onLevel: (Float) -> Unit, onText: (String) -> Unit) = coroutineScope {
        val sounds = Channel<FloatArray>(Channel.UNLIMITED)
        val recording = launch {
            var failure: RecordingException? = null
            try {
                recorder.record().collect {
                    onLevel(loudness(it))
                    sounds.send(it)
                }
            } catch (e: RecordingException) {
                failure = e
            } finally {
                sounds.close(failure)
            }
        }
        val stopping = launch {
            stop.join()
            recording.cancelAndJoin()
        }
        try {
            // why: the model takes about 70 MB, which a microphone that does not open is not worth
            sounds.next()?.let { write(model, language, it, sounds, onText) }
        } finally {
            stopping.cancel()
            recording.cancel()
        }
    }

    private suspend fun write(model: VoiceModel, language: String, first: FloatArray, sounds: ReceiveChannel<FloatArray>, onText: (String) -> Unit) {
        val directory = models.paths(model)?.speech?.parent ?: throw SpeechException("The files of ${model.name} are not here")
        val loaded = recognizer.load(directory, model.name)
        try {
            val session = loaded.listen(language)
            var sound: FloatArray? = first
            try {
                while (sound != null) {
                    onText(session.hear(sound).all)
                    sound = sounds.next()
                }
            } finally {
                // why: also when the microphone was lost, since what was said until then counts; on any other failure this one fails too, and that one is told
                runFinish(session, onText)
            }
        } finally {
            loaded.close()
        }
    }

    private suspend fun runFinish(session: SpeechSession, onText: (String) -> Unit) = try {
        onText(session.finish().all)
    } catch (_: SpeechException) {
        Unit
    }
}

/** The committed text and what follows it. */
private val SpeechText.all: String get() = committed + partial

/** All the sound that waits, in one piece, or the next that comes; null once the recording ended. */
// why: a device slower than the sound falls less behind with one large piece than with many small ones
private suspend fun ReceiveChannel<FloatArray>.next(): FloatArray? {
    val received = receiveCatching()
    received.exceptionOrNull()?.let { throw it }
    val first = received.getOrNull() ?: return null
    val rest = generateSequence { tryReceive().getOrNull() }.toList()
    return if (rest.isEmpty()) first else (listOf(first) + rest).flatten()
}

private fun List<FloatArray>.flatten(): FloatArray {
    val all = FloatArray(sumOf { it.size })
    var at = 0
    for (piece in this) {
        piece.copyInto(all, at)
        at += piece.size
    }
    return all
}

/** The level of a quiet room and that of someone who speaks up, in decibels below the loudest sound there is. */
private const val QUIET = -50f
private const val LOUD = -12f
private const val DECIBELS = 20f

/** How loud [sound] is, from 0, a quiet room, to 1. */
internal fun loudness(sound: FloatArray): Float {
    if (sound.isEmpty()) return 0f
    val power = sqrt(sound.fold(0f) { sum, sample -> sum + sample * sample } / sound.size)
    if (power <= 0f) return 0f
    return ((DECIBELS * log10(power) - QUIET) / (LOUD - QUIET)).coerceIn(0f, 1f)
}
