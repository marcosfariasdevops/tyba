package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestFetcher
import java.io.File
import java.nio.file.Files

internal class FakeHost : DownloadHost {
    private val dir = Files.createTempDirectory("tyba-test-dl").toString()
    override fun locations() = listOf(DownloadLocation(dir))
    override fun unmetered() = true
    override val muxExtension = "mkv"
    override val manifests = ManifestFetcher { _, _, _, _, _, _ -> }
    override suspend fun mux(video: File, audio: File, out: File) {}
}
