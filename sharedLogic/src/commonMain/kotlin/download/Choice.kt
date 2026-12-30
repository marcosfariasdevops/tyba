package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.bestAudio
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.primary

public sealed interface DownloadChoice {
    /** One file: progressive (video+audio) or audio-only. */
    public data class Single(val stream: Stream) : DownloadChoice

    /** Video-only + audio-only, joined by DownloadHost.mux. */
    public data class Separate(val video: Stream, val audio: Stream) : DownloadChoice

    /** HLS/DASH through DownloadHost.manifests (desktop and iOS). */
    public data class Manifest(val stream: Stream, val maxHeight: Int?) : DownloadChoice

    /** Live, nothing usable, or manifest-only where the host cannot fetch manifests ("Download unavailable"). */
    public data object Unavailable : DownloadChoice
}

public fun chooseDownload(
    streams: Streams,
    type: ContentType,
    maxHeight: Int?,
    audioOnly: Boolean,
    audioLanguage: String?,
    manifests: Boolean,
): DownloadChoice {
    if (streams.live || type == ContentType.LIVE) return DownloadChoice.Unavailable
    val all = streams.streams
    val audio = bestAudio(streams, audioLanguage)
    val manifest = if (manifests) {
        (all.firstOrNull { it.kind == StreamKind.DASH } ?: all.firstOrNull { it.kind == StreamKind.HLS })
    } else {
        null
    }
    val progressive = all.filter { it.kind == StreamKind.PROGRESSIVE }

    if (audioOnly) {
        if (audio != null) return DownloadChoice.Single(audio)
        if (manifest != null) return DownloadChoice.Manifest(manifest, null)
        return progressive.minByOrNull { it.height ?: -1 }?.let { DownloadChoice.Single(it) } ?: DownloadChoice.Unavailable
    }

    val candidates = progressive.map<Stream, DownloadChoice> { DownloadChoice.Single(it) } +
        if (audio == null) emptyList() else all.filter { it.kind == StreamKind.VIDEO_ONLY }.map { DownloadChoice.Separate(it, audio) }
    fun height(c: DownloadChoice) = when (c) {
        is DownloadChoice.Single -> c.stream.height
        is DownloadChoice.Separate -> c.video.height
        else -> null
    }
    val prefer = compareBy<DownloadChoice> { it !is DownloadChoice.Single }
    val under = candidates.filter { maxHeight == null || (height(it) ?: Int.MAX_VALUE) <= maxHeight }
    // unknown height ranks lowest; nothing under the cap -> the lowest height
    val pick = if (under.isNotEmpty()) {
        under.sortedWith(compareByDescending<DownloadChoice> { height(it) ?: -1 }.then(prefer)).first()
    } else {
        candidates.sortedWith(compareBy<DownloadChoice> { height(it) ?: -1 }.then(prefer)).firstOrNull()
    }
    return pick ?: manifest?.let { DownloadChoice.Manifest(it, maxHeight) } ?: DownloadChoice.Unavailable
}

private val MIME_EXT = mapOf(
    "video/mp4" to "mp4",
    "video/webm" to "webm",
    "audio/mp4" to "m4a",
    "audio/webm" to "webm",
    "audio/mpeg" to "mp3",
    "audio/ogg" to "ogg",
    "audio/opus" to "opus",
    "audio/aac" to "aac",
)

/** File extension (no dot) for a Single download of [stream]. */
public fun fileExtension(stream: Stream): String {
    stream.mimeType?.substringBefore(';')?.trim()?.lowercase()?.let { MIME_EXT[it] }?.let { return it }
    val suffix = stream.url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "")
    if (suffix.length in 2..4 && suffix.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }) return suffix.lowercase()
    return if (stream.kind == StreamKind.AUDIO_ONLY) "m4a" else "mp4"
}

/** Which sidecar subtitles a download keeps (docs/downloads.md). */
public enum class SubtitleKeep { MINE, ALL, CHOSEN }

/** [languages] are the ones the user reads for [SubtitleKeep.MINE] and the picked ones for [SubtitleKeep.CHOSEN]; [original] is the work's language, null when unknown. */
public data class SubtitleChoice(val keep: SubtitleKeep, val languages: List<String> = emptyList(), val original: String? = null)

/**
 * The sidecar subtitles to keep, in the order listed. A language keeps what people made of it, and the automatic ones only when they made none.
 * An unknown original is the language of the first subtitle a person made. [SubtitleKeep.CHOSEN] falls back to the original when no picked language is there.
 */
public fun pickSubtitles(subtitles: List<Subtitle>, choice: SubtitleChoice): List<Subtitle> {
    if (choice.keep == SubtitleKeep.ALL) return subtitles
    val byLanguage = subtitles.groupBy { primary(it.language) }
    val kept = byLanguage.mapValues { (_, list) -> list.filterNot { it.auto }.ifEmpty { list.take(1) } }
    val original = primary(choice.original ?: subtitles.sortedBy { it.auto }.firstOrNull()?.language)
    val picked = choice.languages.map { primary(it) }.filter { it in kept }
    val wanted = when {
        choice.keep == SubtitleKeep.MINE -> picked + original
        else -> picked.ifEmpty { listOf(original) }
    }.toSet()
    val keep = kept.filterKeys { it in wanted }.values.flatten().toSet()
    return subtitles.filter { it in keep }
}
