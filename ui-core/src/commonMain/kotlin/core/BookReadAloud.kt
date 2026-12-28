package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextRange
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.flow.StateFlow

/** A device capability provided by the app that owns the background playback service. */
interface BookReadAloud {
    val state: StateFlow<BookReadAloudState>

    /** Reads [document] aloud from [offset]. [item] is the book the content gate judges before anything outside the app says [title]. */
    fun play(document: BookDocument, title: String, item: PlayItem, offset: Int)

    fun pause()

    fun stop(document: BookDocument)

    fun setSpeed(speed: BookSpeechSpeed)

    fun setTimer(timer: BookSpeechTimer)
}

enum class BookSpeechSpeed(val multiplier: Float) {
    SLOW(0.75f),
    NORMAL(1f),
    FAST(1.25f),
    FASTER(1.5f),
    DOUBLE(2f),
}

enum class BookSpeechTimer(val minutes: Int?) {
    OFF(null),
    CHAPTER(null),
    MINUTES_15(15),
    MINUTES_30(30),
    MINUTES_60(60),
}

enum class BookSpeechStatus {
    IDLE,
    STARTING,
    PLAYING,
    PAUSED,
    UNAVAILABLE,
    VOICE_UNAVAILABLE,
    AUDIO_UNAVAILABLE,
    EMPTY,
}

data class BookReadAloudState(
    val document: BookDocument? = null,
    val status: BookSpeechStatus = BookSpeechStatus.IDLE,
    val speed: BookSpeechSpeed = BookSpeechSpeed.NORMAL,
    val timer: BookSpeechTimer = BookSpeechTimer.OFF,
    val sentence: BookTextRange? = null,
    val followOffset: Int? = null,
)
