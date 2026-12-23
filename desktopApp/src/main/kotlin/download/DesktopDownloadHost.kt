package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.desktop.SessionMediaBridge
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.requestHeadersFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.okHttp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Path
import java.io.File
import java.io.IOException

class DesktopDownloadHost(
    private val dataDir: File,
    private val metered: StateFlow<Boolean>,
    /** The loopback bridge's URL for ffmpeg and ffprobe, null while the app connects directly. */
    private val bridgeUrl: () -> String?,
    private val ffmpeg: String = "ffmpeg",
    private val ffprobe: String = "ffprobe",
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val network: AppNetwork? = null,
) : DownloadHost {
    override fun locations() = listOf(
        DownloadLocation(File(dataDir, "downloads").absolutePath),
        // shortcut: assumes ~/Videos like the screenshot path; a localized XDG_VIDEOS_DIR is not read, upgrade if users ask
        DownloadLocation(File(System.getProperty("user.home"), "Videos/tyba").absolutePath),
    )

    // why: File answers 0 for a path that is not there, and the download folder is made by the first download, so its nearest parent speaks for it;
    // a volume with no size at all is one the system does not tell about, while a full one has 0 left
    override suspend fun freeBytes(folder: Path): Long? = withContext(ioDispatcher) {
        generateSequence(folder.toFile().absoluteFile) { it.parentFile }.firstOrNull { it.exists() }?.takeIf { it.totalSpace > 0 }?.usableSpace
    }

    override fun unmetered() = !metered.value

    override val muxExtension = "mkv"

    override suspend fun mux(video: Path, audio: Path, out: Path) {
        run(ffmpeg, muxArgs(video.toString(), audio.toString(), out.toString()))
    }

    override val manifests = ManifestFetcher { url, headers, maxHeight, audioOnly, out, onProgress ->
        if (headers is ExtensionRequestHeaders) {
            val appNetwork = network ?: throw IOException("session media routing requires AppNetwork")
            val relay = currentCoroutineContext()[RelayContext]?.proxy
            val bridge = SessionMediaBridge(appNetwork.okHttp(relay)) { hop -> requestHeadersFor(hop, headers) }
            try {
                val routedUrl = bridge.url(url)
                val streams = parseProbe(run(ffprobe, probeArgs(routedUrl, emptyMap()), direct = true))
                val indexes = pickManifestStreams(streams, maxHeight, audioOnly)
                if (indexes.isEmpty()) throw IOException("no streams in manifest")
                run(ffmpeg, manifestArgs(routedUrl, emptyMap(), indexes, out.toString()), direct = true) { line ->
                    progressBytes(line)?.let(onProgress)
                }
            } finally {
                bridge.close()
            }
        } else {
            val streams = parseProbe(run(ffprobe, probeArgs(url, headers)))
            val indexes = pickManifestStreams(streams, maxHeight, audioOnly)
            if (indexes.isEmpty()) throw IOException("no streams in manifest")
            run(ffmpeg, manifestArgs(url, headers, indexes, out.toString())) { line -> progressBytes(line)?.let(onProgress) }
        }
    }

    /** Runs [cmd], feeding stdout lines to [onLine]; returns stdout. Cancelling kills the process. */
    private suspend fun run(cmd: String, args: List<String>, direct: Boolean = false, onLine: (String) -> Unit = {}): String {
        val proxy = if (direct) null else (currentCoroutineContext()[RelayContext]?.proxy?.url ?: bridgeUrl())
        return withContext(ioDispatcher) {
            val p = ProcessBuilder(listOf(cmd) + args).apply { environment().throughProxy(proxy, clear = direct) }.start()
            try {
                coroutineScope {
                    // why: the reader below blocks until the process ends, so the kill has to fire on cancellation itself, not on job completion;
                    // UNDISPATCHED reaches awaitCancellation before the read starts, a killer still waiting for a thread would be dropped by the cancel unrun
                    val killer = launch(start = CoroutineStart.UNDISPATCHED) {
                        try {
                            awaitCancellation()
                        } finally {
                            if (p.isAlive) p.destroyForcibly()
                        }
                    }
                    val err = async { p.errorStream.bufferedReader().readText().takeLast(2000) }
                    val sb = StringBuilder()
                    p.inputStream.bufferedReader().forEachLine {
                        sb.appendLine(it)
                        onLine(it)
                    }
                    val code = p.waitFor()
                    killer.cancel()
                    val tail = err.await()
                    if (code != 0) throw IOException("$cmd exited $code: $tail")
                    sb.toString()
                }
            } catch (e: IOException) {
                // why: the kill closes the process streams under a reader still inside read(), so a cancelled run would fail with "Stream closed" instead of cancelling
                ensureActive()
                throw e
            }
        }
    }
}

// why: ffmpeg reads http_proxy for http and https alike; the environment keeps the proxy's password out of the process list.
// A bridge route reaches its loopback server directly: inherited proxy variables are cleared so ffmpeg never sends the local route to a proxy.
private fun MutableMap<String, String>.throughProxy(url: String?, clear: Boolean = false) {
    if (clear) {
        listOf("http_proxy", "https_proxy", "HTTP_PROXY", "HTTPS_PROXY", "all_proxy", "ALL_PROXY").forEach { remove(it) }
        put("no_proxy", "127.0.0.1,localhost,::1")
        put("NO_PROXY", "127.0.0.1,localhost,::1")
        return
    }
    url ?: return
    listOf("http_proxy", "https_proxy", "HTTP_PROXY", "HTTPS_PROXY").forEach { put(it, url) }
    listOf("no_proxy", "NO_PROXY").forEach { remove(it) }
}
