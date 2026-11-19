package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocation
import java.io.File
import java.nio.file.Files

internal class FakeHost : DownloadHost {
    private val dir = Files.createTempDirectory("tyba-test-dl").toString()
    override fun locations() = listOf(DownloadLocation(dir))
    override fun unmetered() = true
    override val muxExtension = "mkv"
    override val supportsManifests = true
    override suspend fun mux(video: File, audio: File, out: File) {}
    override suspend fun fetchManifest(url: String, headers: Map<String, String>, maxHeight: Int?, audioOnly: Boolean, out: File, onProgress: (Long) -> Unit) {}
}
