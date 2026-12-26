package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

/** One stream of a manifest, as FFmpeg numbers and names it: [type] is `video`, `audio` or something else. */
public data class ManifestStream(val index: Int, val type: String, val height: Int?, val bitrate: Long?)

/** Stream indexes to map: the video with the highest height <= maxHeight (none under: the lowest; null cap: the highest), none when audioOnly; the audio with the highest bitrate (unknown = lowest). */
public fun pickManifestStreams(streams: List<ManifestStream>, maxHeight: Int?, audioOnly: Boolean): List<Int> {
    val videos = if (audioOnly) emptyList() else streams.filter { it.type == "video" }
    val under = videos.filter { maxHeight == null || (it.height ?: 0) <= maxHeight }
    val video = if (under.isNotEmpty()) under.maxBy { it.height ?: 0 } else videos.minByOrNull { it.height ?: 0 }
    val audio = streams.filter { it.type == "audio" }.maxByOrNull { it.bitrate ?: -1L }
    return listOfNotNull(video?.index, audio?.index)
}
