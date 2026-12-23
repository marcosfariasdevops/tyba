package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind

private val SPEECH = setOf(ContentType.PODCAST, ContentType.AUDIOBOOK)
private val VIDEO_FILE = setOf("mp4", "m4v", "mov", "webm", "mkv")

private val NowPlaying.speech: Boolean get() = item.type in SPEECH

/** The stream states a picture: its height, its type or its file's name. A feed's enclosure has no more than its address. */
private fun Stream.statesPicture(): Boolean = when (kind) {
    StreamKind.VIDEO_ONLY -> true
    StreamKind.PROGRESSIVE -> height != null || mimeType?.startsWith("video/") == true || url.substringBefore('?').substringBefore('#').substringAfterLast('.').lowercase() in VIDEO_FILE
    else -> false
}

/**
 * Whether [np] plays on the audio page (docs/player.md) rather than the video one: music, a podcast or an audiobook that plays as audio only, or
 * whose source has no picture. Until the streams are known, speech is taken for audio and music stays on the page of the item [before] it, so an
 * album's tracks follow one another on one page.
 */
public fun showsAudioPage(np: NowPlaying, es: EngineState, before: Boolean = false): Boolean {
    val streams = np.streams
    return when {
        !np.speech && !isMusic(np.item, np.detail) -> false

        np.audioOnly -> true

        streams == null -> np.speech || before

        // why: an engine counts a sound file's embedded cover as a picture, so its heights are asked only for a stream that picks among several
        np.speech -> streams.streams.none { it.statesPicture() } && !(hasAdaptive(streams) && es.videoHeights.isNotEmpty())

        else -> streams.streams.isNotEmpty() && streams.streams.all { it.kind == StreamKind.AUDIO_ONLY }
    }
}

/** Whether turning audio only off may bring a picture to [np]. */
public fun offersPicture(np: NowPlaying): Boolean {
    val streams = np.streams?.takeIf { np.audioOnly } ?: return false
    return if (np.speech) hasAdaptive(streams) || streams.streams.any { it.statesPicture() } else streams.streams.any { it.kind != StreamKind.AUDIO_ONLY }
}
