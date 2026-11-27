package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import java.io.File

internal class FakeHost(val dir: File, manifestsOn: Boolean = false) : DownloadHost {
    var metered = false
    val muxed = mutableListOf<Pair<File, File>>()
    val fetched = mutableListOf<String>()

    override fun locations() = listOf(DownloadLocation(File(dir, "a").path), DownloadLocation(File(dir, "b").path, "SD"))
    var onUnmetered: () -> Unit = {}
    override fun unmetered(): Boolean {
        onUnmetered()
        return !metered
    }
    override val muxExtension = "mkv"

    override suspend fun mux(video: File, audio: File, out: File) {
        muxed += video to audio
        out.writeBytes(video.readBytes() + audio.readBytes())
    }

    override val manifests = if (!manifestsOn) {
        null
    } else {
        ManifestFetcher { url, _, maxHeight, audioOnly, out, _ ->
            val s = "manifest:$url:$maxHeight:$audioOnly"
            fetched += s
            out.writeText(s)
        }
    }
}
