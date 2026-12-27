package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

/** One stream of a manifest, as FFmpeg numbers and names it: [type] is `video`, `audio` or something else, [programs] are the ones it is in. */
public data class ManifestStream(val index: Int, val type: String, val height: Int?, val bitrate: Long?, val programs: Set<Int> = emptySet())

/**
 * Stream indexes to map: the video with the highest height <= maxHeight (none under: the lowest; null cap: the highest), none when audioOnly; the
 * audio with the highest bitrate (unknown = lowest) among those in the video's programs and those in more than one, or among all when the video's
 * programs have none.
 */
// why: FFmpeg makes a program of each HLS variant, so audio muxed into another one is read from that variant's segments, all of which would be
// fetched for it; a stream in more than one program is a rendition with a playlist of its own
public fun pickManifestStreams(streams: List<ManifestStream>, maxHeight: Int?, audioOnly: Boolean): List<Int> {
    val videos = if (audioOnly) emptyList() else streams.filter { it.type == "video" }
    val under = videos.filter { maxHeight == null || (it.height ?: 0) <= maxHeight }
    val video = if (under.isNotEmpty()) under.maxBy { it.height ?: 0 } else videos.minByOrNull { it.height ?: 0 }
    val audios = streams.filter { it.type == "audio" }
    val own = audios.filter { audio -> audio.programs.any { it in video?.programs.orEmpty() } }
    val from = if (own.isEmpty()) audios else audios.filter { it in own || it.programs.size > 1 }
    val audio = from.maxByOrNull { it.bitrate ?: -1L }
    return listOfNotNull(video?.index, audio?.index)
}
