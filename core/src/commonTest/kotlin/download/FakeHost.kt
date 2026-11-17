package io.gitlab.marcosfariasdev.tyba.core.download

import java.io.File

internal class FakeHost(val dir: File, override val supportsManifests: Boolean = false) : DownloadHost {
    var metered = false
    val muxed = mutableListOf<Pair<File, File>>()
    val manifests = mutableListOf<String>()

    override fun locations() = listOf(DownloadLocation(File(dir, "a").path), DownloadLocation(File(dir, "b").path, "SD"))
    override fun unmetered() = !metered
    override val muxExtension = "mkv"

    override suspend fun mux(video: File, audio: File, out: File) {
        muxed += video to audio
        out.writeBytes(video.readBytes() + audio.readBytes())
    }

    override suspend fun fetchManifest(url: String, headers: Map<String, String>, maxHeight: Int?, audioOnly: Boolean, out: File, onProgress: (Long) -> Unit) {
        val s = "manifest:$url:$maxHeight:$audioOnly"
        manifests += s
        out.writeText(s)
    }
}
