package io.gitlab.marcosfariasdev.tyba.desktop.shots

import io.gitlab.marcosfariasdev.tyba.core.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.core.download.ManifestFetcher
import java.io.File

internal object ShotsHost : DownloadHost {
    override fun locations() = listOf(DownloadLocation("/home/user/.local/share/tyba/downloads"), DownloadLocation("/home/user/Videos/tyba"))
    override fun unmetered() = true
    override val muxExtension = "mkv"
    override val manifests = ManifestFetcher { _, _, _, _, _, _ -> }
    override suspend fun mux(video: File, audio: File, out: File) {}
}
