package io.gitlab.marcosfariasdev.tyba.book

import android.content.Context
import android.content.Intent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookReadAloud
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookReadAloudState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookSpeechSpeed
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookSpeechStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BookSpeechTimer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/** [item] is the book as the content gate judges it, and [title] its name. */
internal class SpeechRequest(val document: BookDocument, val title: String, private val item: PlayItem, val offset: Int) {
    val id: String = UUID.randomUUID().toString()

    /** Whether the notification may say [title] under [gate]; not while the gate is not known. */
    fun mayBeNamed(gate: ContentGate?): Boolean = gate?.mayName(item) == true
}

/** Main-thread bridge. Book text stays in memory and never travels in notification intents. */
internal class AndroidBookReadAloud(private val context: Context) : BookReadAloud {
    private val current = MutableStateFlow(BookReadAloudState())
    override val state = current.asStateFlow()
    var service: BookSpeechService? = null
    private var pending: SpeechRequest? = null

    /** The content gate as last told by [follow]; null until then. */
    var gate: ContentGate? = null
        private set

    override fun play(document: BookDocument, title: String, item: PlayItem, offset: Int) {
        val active = current.value
        if (active.document === document) {
            when (active.status) {
                BookSpeechStatus.PAUSED -> {
                    service?.resume()
                    return
                }

                BookSpeechStatus.STARTING, BookSpeechStatus.PLAYING -> return

                else -> Unit
            }
        }
        service?.end()
        pending = SpeechRequest(document, title, item, offset)
        publish { copy(document = document, status = BookSpeechStatus.STARTING, sentence = null, followOffset = null) }
        try {
            context.startService(Intent(context, BookSpeechService::class.java))
        } catch (_: IllegalStateException) {
            startFailed()
        } catch (_: SecurityException) {
            startFailed()
        }
    }

    private fun startFailed() {
        pending = null
        finished(BookSpeechStatus.AUDIO_UNAVAILABLE)
    }

    /** Names or masks the book in the notification by [gate] (docs/ui.md, "SFW toggle"). */
    fun follow(gate: ContentGate) {
        if (gate == this.gate) return
        this.gate = gate
        service?.gateChanged()
    }

    fun takeRequest(): SpeechRequest? = pending.also { pending = null }

    override fun pause() {
        service?.pause()
    }

    override fun stop(document: BookDocument) {
        if (current.value.document !== document) return
        pending = null
        service?.end()
        publish { copy(document = null, status = BookSpeechStatus.IDLE, sentence = null, followOffset = null) }
    }

    override fun setSpeed(speed: BookSpeechSpeed) {
        publish { copy(speed = speed) }
        service?.speedChanged()
    }

    override fun setTimer(timer: BookSpeechTimer) {
        publish { copy(timer = timer) }
        service?.timerChanged()
    }

    fun finished(status: BookSpeechStatus) {
        publish { copy(status = status, sentence = null) }
    }

    fun publish(update: BookReadAloudState.() -> BookReadAloudState) {
        current.value = current.value.update()
    }
}
