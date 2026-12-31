@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.BridgedManifests
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SystemDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okio.Path
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSystemFreeSize
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSNumber

/** Downloads into the app's own folder. */
internal class IosDownloadHost(
    private val dataDir: Path,
    private val device: DeviceState,
    private val remuxer: Remuxer,
    network: AppNetwork,
    proxies: LoopbackProxies,
    override val systemDownloads: SystemDownloads? = null,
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
            val failure = remuxer.join(video.toString(), audio.toString(), out.toString(), Watching { isActive })
            // why: a cancelled join says that it was stopped, which is no fault of the files
            ensureActive()
            failure.orThrow("Could not join the video with its audio")
            joined = true
        } finally {
            // why: the queue keeps partial files for the next try, which would take half a join for a download to go on with
            if (!joined) runCatchingExceptions { systemFileSystem().delete(out) }
        }
    }

    override val manifests: ManifestFetcher = BridgedManifests(network, proxies, RemuxerCopier(remuxer), ioDispatcher)
}
