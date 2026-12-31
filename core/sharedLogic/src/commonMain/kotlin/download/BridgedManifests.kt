package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.requestHeadersFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.TlsBridge
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.resolved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv.withoutTls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayContext
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okio.IOException
import okio.Path

/** How long a server may send nothing in the middle of an answer. */
private const val STALL_MILLIS = 30_000L

// why: FFmpeg asks once and skips a segment that fails, so what may pass is tried again here, well within FFmpeg's own stall timeout
private const val MORE_TRIES = 2
private const val RETRY_PAUSE_MILLIS = 300L

private const val REPORT_BYTES = 64 * 1024

/** What reads a manifest and saves streams of it, with nothing but `http` through the proxy it is given. Each call blocks its thread and throws an [IOException]. */
public interface ManifestCopier {
    /** The streams of the manifest at [url], for as long as [proceed] says so. */
    public fun streams(url: String, proxy: String, proceed: () -> Boolean): List<ManifestStream>

    /** Writes the streams [indexes] of the manifest at [url] into [out], for as long as [proceed], which gets the bytes written so far, says so. */
    public fun save(url: String, proxy: String, indexes: List<Int>, out: Path, proceed: (written: Long) -> Boolean)
}

/**
 * Saves manifests with a [ManifestCopier] inside the app, where the desktop runs ffmpeg: the copier's only way out is a loopback proxy that lives
 * as long as the download, whose requests the app's own client makes, or the client of the relay the source goes through, always over TLS.
 */
public class BridgedManifests(
    private val network: AppNetwork,
    private val proxies: LoopbackProxies,
    private val copier: ManifestCopier,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ManifestFetcher {
    override suspend fun fetch(url: String, headers: Map<String, String>, maxHeight: Int?, audioOnly: Boolean, out: Path, onProgress: (bytes: Long) -> Unit) {
        if (!url.startsWith("https://", ignoreCase = true)) throw IOException("This stream is not encrypted (http), and only https downloads here")
        val arrivals = Arrivals(::resolved)
        val relay = currentCoroutineContext()[RelayContext]?.proxy
        (relay?.httpClient { patient() } ?: network.httpClient { patient() }).use { http ->
            val bridge = TlsBridge(http, { requestHeadersFor(it, headers) }, arrivals)
            proxies.open(dial = { host, port -> bridge.dial(host, port) }).use { proxy ->
                var saved = false
                try {
                    withContext(ioDispatcher) { save(withoutTls(url), proxy.address(), maxHeight, audioOnly, out, arrivals, onProgress) }
                    // why: FFmpeg skips a segment it could not get and ends well, and a damaged file is worse than a failed download
                    arrivals.finish()?.let { throw it }
                    saved = true
                } catch (e: IOException) {
                    // why: a cancelled copy says that it was stopped, which is no fault of the media
                    currentCoroutineContext().ensureActive()
                    throw arrivals.lost ?: e
                } finally {
                    // why: the queue keeps partial files for the next try, which would take a part of a copy for a download to go on with
                    if (!saved) systemFileSystem().deleteQuietly(out)
                }
            }
        }
    }

    private suspend fun save(url: String, proxy: String, maxHeight: Int?, audioOnly: Boolean, out: Path, arrivals: Arrivals, onProgress: (Long) -> Unit) {
        val work = currentCoroutineContext()
        val indexes = pickManifestStreams(copier.streams(url, proxy) { work.isActive }, maxHeight, audioOnly)
        if (indexes.isEmpty()) throw IOException("no streams in manifest")
        arrivals.startSaving()
        var reported = 0L
        copier.save(url, proxy, indexes, out) { written ->
            // why: FFmpeg has its streams before it writes the head of the file
            if (written > 0) arrivals.streamsChosen()
            if (written - reported >= REPORT_BYTES) {
                reported = written
                onProgress(written)
            }
            work.isActive && arrivals.lost == null
        }
    }
}

private fun HttpClientConfig<*>.patient() {
    followRedirects = false
    install(HttpTimeout) { socketTimeoutMillis = STALL_MILLIS }
    install(HttpRequestRetry) {
        retryOnExceptionOrServerErrors(MORE_TRIES)
        delayMillis { tries -> tries * RETRY_PAUSE_MILLIS }
    }
}
