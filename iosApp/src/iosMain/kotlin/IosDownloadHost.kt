@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okio.IOException
import okio.Path
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSNumber

/** Copies streams between files without encoding them again. The Swift shell brings it, since only a Mac can give Kotlin a view of FFmpeg's C functions. */
public interface Remuxer {
    /** Writes the video of the file [video] and the audio of [audio] into the Matroska file [out], for as long as [proceed] says so; returns what went wrong. */
    public fun join(video: String, audio: String, out: String, proceed: () -> Boolean): String?
}

/** Downloads into the app's own folder. Nothing here saves a manifest yet. */
internal class IosDownloadHost(
    private val dataDir: Path,
    private val device: DeviceState,
    private val remuxer: Remuxer,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DownloadHost {
    override fun locations(): List<DownloadLocation> = listOf(DownloadLocation((dataDir / "downloads").toString()))

    // why: an app has one volume, so the folder does not matter
    override suspend fun freeBytes(folder: Path): Long? = (NSFileManager.defaultManager.attributesOfFileSystemForPath(NSHomeDirectory(), null)?.get(NSFileSystemFreeSize) as? NSNumber)?.longLongValue

    override fun unmetered(): Boolean = !device.metered.value

    override val muxExtension: String = "mkv"

    override suspend fun mux(video: Path, audio: Path, out: Path): Unit = withContext(ioDispatcher) {
        var joined = false
        try {
            val failure = remuxer.join(video.toString(), audio.toString(), out.toString()) { isActive }
            // why: a cancelled join says that it was stopped, which is no fault of the files
            ensureActive()
            if (failure != null) throw IOException("Could not join the video with its audio: $failure")
            joined = true
        } finally {
            // why: the queue keeps partial files for the next try, which would take half a join for a download to go on with
            if (!joined) runCatchingExceptions { systemFileSystem().delete(out) }
        }
    }

    override val manifests: ManifestFetcher? = null
}
