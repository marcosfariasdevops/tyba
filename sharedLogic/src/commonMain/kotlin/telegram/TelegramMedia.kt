package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

/** The kinds of media a channel is listed by. */
public enum class TelegramMediaKind { VIDEO, AUDIO, DOCUMENT }

/** One message of a channel that carries a video, a sound or a file. */
public data class TelegramMedia(
    val channel: Long,
    /** The message's number in its channel, the same on every device and in a t.me link. */
    val message: Long,
    val kind: TelegramMediaKind,
    /** What is written under it; empty when nothing is. */
    val caption: String = "",
    /** Empty when the file was sent without a name. */
    val fileName: String = "",
    val mimeType: String = "",
    /** The title and the performer in the sound's own tags. */
    val title: String = "",
    val performer: String = "",
    val durationSeconds: Int? = null,
    val publishedAtMillis: Long = 0,
    /** Telegram marks it, or its channel, as sensitive content. */
    val sensitive: Boolean = false,
    val hasPicture: Boolean = false,
) {
    // why: what a channel publishes must not reach a log line or a crash report
    override fun toString(): String = "TelegramMedia"
}
