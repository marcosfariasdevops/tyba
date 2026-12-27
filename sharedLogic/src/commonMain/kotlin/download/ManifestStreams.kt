package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

/** One stream of a manifest, as FFmpeg numbers and names it: [type] is `video`, `audio` or something else, [programs] are the ones it is in. */
public data class ManifestStream(val index: Int, val type: String, val height: Int?, val bitrate: Long?, val programs: Set<Int> = emptySet())

/**
 * Stream indexes to map: the video with the highest height <= maxHeight (none under: the lowest; null cap: the highest), among equals the one with
 * the best audio in its programs, none when audioOnly. The audio is the one with the highest bitrate (unknown = lowest) of all when that is in
 * more than one program, else the best that only the video's programs have, else the best in them, else the best of all.
 */
// why: FFmpeg makes a program of each HLS variant, so audio muxed into another one is read from that variant's segments, all of which would be
// fetched for it; a stream in more than one program is a rendition with a playlist of its own
public fun pickManifestStreams(streams: List<ManifestStream>, maxHeight: Int?, audioOnly: Boolean): List<Int> {
    val videos = if (audioOnly) emptyList() else streams.filter { it.type == "video" }
    val under = videos.filter { maxHeight == null || (it.height ?: 0) <= maxHeight }
    val height = if (under.isNotEmpty()) under.maxOf { it.height ?: 0 } else videos.minOfOrNull { it.height ?: 0 }
    val audios = streams.filter { it.type == "audio" }
    fun beside(video: ManifestStream) = audios.filter { audio -> audio.programs.any { it in video.programs } }
    val video = videos.filter { (it.height ?: 0) == height }.maxByOrNull { beside(it).best()?.bitrate ?: -1L }
    val own = video?.let(::beside).orEmpty()
    val best = audios.best()
    val audio = best?.takeIf { it.programs.size > 1 } ?: own.filter { it.programs.size == 1 }.best() ?: own.best() ?: best
    return listOfNotNull(video?.index, audio?.index)
}

private fun List<ManifestStream>.best(): ManifestStream? = maxByOrNull { it.bitrate ?: -1L }
