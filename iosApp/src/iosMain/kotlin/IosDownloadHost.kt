@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestFetcher
import kotlinx.cinterop.ExperimentalForeignApi
import okio.IOException
import okio.Path
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSNumber

/** Downloads into the app's own folder. Joining a video with its audio and saving a manifest need AVFoundation, which nothing here calls yet. */
internal class IosDownloadHost(private val dataDir: Path) : DownloadHost {
    override fun locations(): List<DownloadLocation> = listOf(DownloadLocation((dataDir / "downloads").toString()))

    // why: an app has one volume, so the folder does not matter
    override suspend fun freeBytes(folder: Path): Long? = (NSFileManager.defaultManager.attributesOfFileSystemForPath(NSHomeDirectory(), null)?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue

    // why: only NWPathMonitor knows, and spending someone's mobile data on a guess is worse than an archive download that waits
    override fun unmetered(): Boolean = false

    override val muxExtension: String = "mp4"

    override suspend fun mux(video: Path, audio: Path, out: Path): Unit = throw MuxNotOnIosException()

    override val manifests: ManifestFetcher? = null
}

/** The item has its video and its audio in two files, which iOS cannot join yet. */
internal class MuxNotOnIosException : IOException("Not implemented on iOS yet: joining a video with its audio")
