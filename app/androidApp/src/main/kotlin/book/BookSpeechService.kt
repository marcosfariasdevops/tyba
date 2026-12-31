package io.gitlab.marcosfariasdev.tyba.book

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import io.gitlab.marcosfariasdev.tyba.player.AndroidPlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookSpeechStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookSpeechTimer
import org.koin.android.ext.android.inject
import java.util.Locale
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Keeps the ebook's speech alive independently of the activity and serializes all playback events on the main thread. */
internal class BookSpeechService :
    Service(),
    SpeechProgress {
    private val main = Handler(Looper.getMainLooper())
    private val platform: AndroidPlayerPlatform by inject()
    private val bridge get() = platform.speech
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val media get() = platform.media3.sessionPlayer
    private val controls by lazy { BookSpeechNotification(this) }
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:BookSpeech")
    }

    private var request: SpeechRequest? = null
    private var cursor: SpeechCursor? = null
    private var voice: SystemBookVoice? = null
    private var focus: AudioFocusRequest? = null
    private var focusGeneration = 0
    private var foreground = false
    private var deadline: Long? = null
    private val timedStop = Runnable { end() }
    private val pauseGrace = Runnable { leaveForeground() }
    private val initTimeout = Runnable { end(BookSpeechStatus.UNAVAILABLE) }
    private val mediaListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) pause()
        }
    }
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }

    override fun onCreate() {
        super.onCreate()
        bridge.service = this
        media.addListener(mediaListener)
        ContextCompat.registerReceiver(this, noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == null) {
            val next = bridge.takeRequest()
            if (next != null) {
                start(next)
            } else if (request == null) {
                stopSelf(startId)
            }
        } else if (intent.getStringExtra(SPEECH_REQUEST_ID) == request?.id && request != null) {
            when (action) {
                SPEECH_RESUME -> resume()
                SPEECH_PAUSE -> pause()
                SPEECH_STOP -> end()
            }
        } else if (request == null) {
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun start(next: SpeechRequest) {
        request = next
        if (!promote()) {
            end(BookSpeechStatus.AUDIO_UNAVAILABLE)
            return
        }
        val locale = next.document.language?.let(Locale::forLanguageTag)?.takeIf { it.language.isNotEmpty() } ?: Locale.getDefault()
        cursor = SpeechCursor(next.document.spokenSentences(next.offset, locale, TextToSpeech.getMaxSpeechInputLength()).iterator())
        if (cursor?.current == null) {
            end(BookSpeechStatus.EMPTY)
            return
        }
        if (!takeFocus()) {
            end(BookSpeechStatus.AUDIO_UNAVAILABLE)
            return
        }
        val initialized = { available: Boolean -> voiceInitialized(next, locale, available) }
        main.postDelayed(initTimeout, 15.seconds.inWholeMilliseconds)
        voice = SystemBookVoice(applicationContext, main, this, initialized)
        timerChanged()
    }

    private fun voiceInitialized(next: SpeechRequest, locale: Locale, available: Boolean) {
        if (request !== next) return
        main.removeCallbacks(initTimeout)
        val failure = if (available) voice?.prepare(locale) else BookSpeechStatus.UNAVAILABLE
        when {
            failure != null -> end(failure)
            bridge.state.value.status != BookSpeechStatus.PAUSED -> speak()
        }
    }

    private fun promote(): Boolean {
        val active = request ?: return false
        try {
            ServiceCompat.startForeground(
                this,
                BOOK_SPEECH_NOTIFICATION_ID,
                controls.build(active, active.mayBeNamed(bridge.gate), starting = voice == null, paused = false),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } catch (_: IllegalStateException) {
            return false
        } catch (_: SecurityException) {
            return false
        }
        foreground = true
        return true
    }

    private fun takeFocus(): Boolean {
        // why: the radio/player is in the same process, so pause it explicitly even on engines that don't arbitrate within an app.
        media.pause()
        val generation = ++focusGeneration
        val claim = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(BookSpeechAudio)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener({ change -> if (generation == focusGeneration && change < 0) pause() }, main)
            .build()
        if (audio.requestAudioFocus(claim) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        focus = claim
        return true
    }

    private fun releaseFocus() {
        focusGeneration++
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }

    private fun speak() {
        val now = cursor ?: return
        val sentence = now.current ?: return
        if (expired()) {
            end()
            return
        }
        // why: a bounded partial lock keeps the gap between utterances and the sleep timer alive with the display off.
        releaseWakeLock()
        wakeLock.acquire(10.minutes.inWholeMilliseconds)
        val spoken = voice?.speak(sentence.text, bridge.state.value.speed.multiplier, now.begin()) == true
        if (!spoken) end(BookSpeechStatus.UNAVAILABLE)
    }

    override fun started(token: String) {
        val sentence = currentSentence(token) ?: return
        val active = request ?: return
        val starting = bridge.state.value.status == BookSpeechStatus.STARTING
        bridge.publish {
            val offset = followOffset.takeIf { this.sentence == sentence.range } ?: sentence.range.start
            copy(status = BookSpeechStatus.PLAYING, sentence = sentence.range, followOffset = offset)
        }
        if (starting) controls.update(active, active.mayBeNamed(bridge.gate), paused = false)
    }

    override fun range(token: String, start: Int) {
        val sentence = currentSentence(token) ?: return
        if (start in sentence.text.indices) {
            val offset = sentence.range.start + start
            bridge.publish {
                val current = followOffset.takeIf { this.sentence == sentence.range } ?: sentence.range.start
                if (offset >= current) copy(sentence = sentence.range, followOffset = offset) else this
            }
        }
    }

    override fun done(token: String) {
        val now = cursor ?: return
        if (!now.accepts(token)) return
        if (now.finish(token, bridge.state.value.timer == BookSpeechTimer.CHAPTER)) {
            speak()
        } else {
            end()
        }
    }

    override fun failed(token: String, status: BookSpeechStatus) {
        if (currentSentence(token) != null) end(status)
    }

    private fun currentSentence(token: String): SpokenSentence? = cursor?.takeIf { it.accepts(token) }?.current

    fun pause() {
        val active = request ?: return
        if (bridge.state.value.status == BookSpeechStatus.PAUSED) return
        cursor?.interrupt()
        voice?.stop()
        releaseFocus()
        releaseWakeLock()
        bridge.publish { copy(status = BookSpeechStatus.PAUSED) }
        controls.update(active, active.mayBeNamed(bridge.gate), paused = true)
        // why: a lock-screen pause is often brief; keep system resume available during the pause without holding audio focus.
        if (foreground) main.postDelayed(pauseGrace, 5.minutes.inWholeMilliseconds)
    }

    fun resume() {
        if (bridge.state.value.status != BookSpeechStatus.PAUSED || request == null) return
        main.removeCallbacks(pauseGrace)
        if (expired()) {
            end()
        } else if (promote() && takeFocus()) {
            bridge.publish { copy(status = BookSpeechStatus.STARTING, sentence = null) }
            if (!main.hasCallbacks(initTimeout)) speak()
        } else {
            end(BookSpeechStatus.AUDIO_UNAVAILABLE)
        }
    }

    /** The content gate changed, so the notification may have to name the book or stop naming it. */
    fun gateChanged() {
        val active = request ?: return
        val status = bridge.state.value.status
        controls.update(active, active.mayBeNamed(bridge.gate), paused = status == BookSpeechStatus.PAUSED, starting = status == BookSpeechStatus.STARTING)
    }

    fun speedChanged() {
        if (bridge.state.value.status != BookSpeechStatus.PLAYING) return
        cursor?.interrupt()
        voice?.stop()
        bridge.publish { copy(sentence = null) }
        speak()
    }

    fun timerChanged() {
        if (request == null) return
        main.removeCallbacks(timedStop)
        val duration = bridge.state.value.timer.minutes?.minutes?.inWholeMilliseconds
        deadline = duration?.let { SystemClock.elapsedRealtime() + it }
        if (duration != null) main.postDelayed(timedStop, duration)
    }

    private fun leaveForeground() {
        if (foreground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
            foreground = false
        }
    }

    private fun expired(): Boolean = deadline?.let { SystemClock.elapsedRealtime() >= it } == true

    private fun releaseWakeLock() {
        if (wakeLock.isHeld) wakeLock.release()
    }

    fun end(status: BookSpeechStatus = BookSpeechStatus.IDLE) {
        clear(status)
        stopSelf()
    }

    private fun clear(status: BookSpeechStatus) {
        if (request == null) return
        request = null
        main.removeCallbacks(initTimeout)
        main.removeCallbacks(timedStop)
        main.removeCallbacks(pauseGrace)
        deadline = null
        cursor = null
        voice?.close()
        voice = null
        releaseFocus()
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        foreground = false
        controls.clear()
        bridge.finished(status)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        end()
    }

    override fun onDestroy() {
        clear(BookSpeechStatus.IDLE)
        controls.close()
        media.removeListener(mediaListener)
        unregisterReceiver(noisyReceiver)
        if (bridge.service === this) bridge.service = null
        super.onDestroy()
    }
}
