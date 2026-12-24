package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

/** The kinds of media a channel is listed by. */
public enum class TelegramMediaKind { VIDEO, AUDIO, DOCUMENT, PICTURE }

/** The [id] of a file as it was sent; the other qualities have Telegram's own. */
public const val TELEGRAM_SENT_FILE: Long = 0

/** One file of a message: [height] is the number a video's quality goes by, null when it is not known. */
public data class TelegramMediaFile(val id: Long, val size: Long, val height: Int? = null, val mimeType: String = "")

/** One message of a channel that carries a video, a sound, a file or a picture. */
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
    /** What the messages sent together share; null for one sent alone. */
    val album: Long? = null,
    /** What it can be played from: the file as it was sent first, then the other qualities Telegram made of a video. */
    val files: List<TelegramMediaFile> = emptyList(),
    /** False when the channel forbids saving what it publishes. */
    val canBeSaved: Boolean = true,
) {
    // why: what a channel publishes must not reach a log line or a crash report
    override fun toString(): String = "TelegramMedia"
}
