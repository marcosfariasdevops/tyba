package io.gitlab.marcosfariasdev.tyba.desktop.shots

import io.gitlab.marcosfariasdev.tyba.core.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocation
import java.io.File

internal object ShotsHost : DownloadHost {
    override fun locations() = listOf(DownloadLocation("/home/user/.local/share/tyba/downloads"), DownloadLocation("/home/user/Videos/tyba"))
    override fun unmetered() = true
    override val muxExtension = "mkv"
    override val supportsManifests = true
    override suspend fun mux(video: File, audio: File, out: File) {}
    override suspend fun fetchManifest(url: String, headers: Map<String, String>, maxHeight: Int?, audioOnly: Boolean, out: File, onProgress: (Long) -> Unit) {}
}
