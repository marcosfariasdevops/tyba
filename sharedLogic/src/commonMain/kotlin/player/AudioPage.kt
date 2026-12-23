package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle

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
 * whose source has no picture. Until that is known the player stays on the page it has ([before], null when it has just opened), so an album's tracks
 * follow one another on one page and a reload does not throw the picture's surface away; one that has just opened takes speech for audio.
 */
public fun showsAudioPage(np: NowPlaying, es: EngineState, before: Boolean? = null): Boolean {
    val streams = np.streams
    return when {
        !np.speech && !isMusic(np.item, np.detail) -> false

        np.audioOnly -> true

        streams == null -> before ?: np.speech

        // why: an engine counts a sound file's embedded cover as a picture, so its heights are asked only for a stream that picks among several
        np.speech -> when {
            streams.streams.any { it.statesPicture() } -> false

            !hasAdaptive(streams) -> true

            es.videoHeights.isNotEmpty() -> false

            // why: the engine knows its tracks once it can play, and until then no heights only means that it has not read the playlist
            else -> es.prepared || es.started || before ?: true
        }

        else -> streams.streams.isNotEmpty() && streams.streams.all { it.kind == StreamKind.AUDIO_ONLY }
    }
}

/**
 * The captions a podcast or an audiobook has in place of a transcript (docs/player.md), for the audio page, which has no picture to write them on: the
 * ones in the [saved] captions language, else in the one spoken, else the first, a source's own before speech-recognised ones. Null when there are none
 * or the item has a transcript.
 */
public fun captionsToRead(np: NowPlaying, saved: String): Subtitle? {
    val streams = np.streams?.takeIf { np.speech && !np.live && np.transcript.isEmpty() } ?: return null
    val tracks = streams.subtitles.sortedBy { it.auto }
    return listOfNotNull(saved.ifEmpty { null }, spokenLanguage(streams, np.audioLanguage)).firstNotNullOfOrNull { want -> tracks.firstOrNull { primary(it.language) == primary(want) } }
        ?: tracks.firstOrNull()
}

/** Whether turning audio only off may bring a picture to [np]. */
public fun offersPicture(np: NowPlaying): Boolean = np.audioOnly && np.streams != null && hasPicture(np)

/** Whether the source may have a picture for [np]; until its streams are known, all but speech and music does. */
public fun hasPicture(np: NowPlaying): Boolean {
    val streams = np.streams ?: return !np.speech && !isMusic(np.item, np.detail)
    return if (np.speech) hasAdaptive(streams) || streams.streams.any { it.statesPicture() } else streams.streams.any { it.kind != StreamKind.AUDIO_ONLY }
}
