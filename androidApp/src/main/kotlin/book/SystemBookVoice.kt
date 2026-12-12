package io.gitlab.marcosfariasdev.tyba.book

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import io.gitlab.marcosfariasdev.tyba.sharedui.book.BookSpeechStatus
import java.util.Locale

internal val BookSpeechAudio = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

internal interface SpeechProgress {
    fun started(token: String)
    fun range(token: String, start: Int)
    fun done(token: String)
    fun failed(token: String, status: BookSpeechStatus)
}

/** Sends every engine callback through the service's main looper. */
internal class SystemBookVoice(
    context: Context,
    main: Handler,
    listener: SpeechProgress,
    ready: (Boolean) -> Unit,
) {
    private val engine = TextToSpeech(context) { status -> main.post { ready(status == TextToSpeech.SUCCESS) } }

    init {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) {
                main.post { listener.started(utteranceId) }
            }

            override fun onRangeStart(utteranceId: String, start: Int, end: Int, frame: Int) {
                main.post { listener.range(utteranceId, start) }
            }

            override fun onDone(utteranceId: String) {
                main.post { listener.done(utteranceId) }
            }

            @Deprecated("TextToSpeech engines can report an error without a code")
            override fun onError(utteranceId: String) {
                main.post { listener.failed(utteranceId, BookSpeechStatus.UNAVAILABLE) }
            }

            override fun onError(utteranceId: String, errorCode: Int) {
                val status = if (errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET) BookSpeechStatus.VOICE_UNAVAILABLE else BookSpeechStatus.UNAVAILABLE
                main.post { listener.failed(utteranceId, status) }
            }

            override fun onStop(utteranceId: String, interrupted: Boolean) {
                main.post { listener.failed(utteranceId, BookSpeechStatus.UNAVAILABLE) }
            }
        })
    }

    fun prepare(locale: Locale): BookSpeechStatus? {
        if (engine.setAudioAttributes(BookSpeechAudio) != TextToSpeech.SUCCESS) return BookSpeechStatus.UNAVAILABLE
        val choices = engine.voices.orEmpty().filter { it.installedLocally() && it.locale.language == locale.language }
        val voice = engine.voice?.takeIf { it in choices && it.locale == locale }
            ?: choices.firstOrNull { it.locale == locale }
            ?: choices.firstOrNull { it.locale.country == locale.country }
            ?: engine.voice?.takeIf { it in choices }
            ?: choices.firstOrNull()
        return if (voice == null || engine.setVoice(voice) != TextToSpeech.SUCCESS) BookSpeechStatus.VOICE_UNAVAILABLE else null
    }

    fun speak(text: String, speed: Float, token: String): Boolean =
        engine.setSpeechRate(speed) == TextToSpeech.SUCCESS && engine.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), token) == TextToSpeech.SUCCESS

    fun stop() {
        engine.stop()
    }

    fun close() {
        stop()
        engine.shutdown()
    }
}

private fun Voice.installedLocally(): Boolean = !isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty()
