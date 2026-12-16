package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestFetcher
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
) : DownloadHost {
    override fun locations() = listOf(
        DownloadLocation(File(dataDir, "downloads").absolutePath),
        // shortcut: assumes ~/Videos like the screenshot path; a localized XDG_VIDEOS_DIR is not read, upgrade if users ask
        DownloadLocation(File(System.getProperty("user.home"), "Videos/tyba").absolutePath),
    )

    override fun unmetered() = !metered.value

    override val muxExtension = "mkv"

    override suspend fun mux(video: Path, audio: Path, out: Path) {
        run(ffmpeg, muxArgs(video.toString(), audio.toString(), out.toString()))
    }

    override val manifests = ManifestFetcher { url, headers, maxHeight, audioOnly, out, onProgress ->
        val streams = parseProbe(run(ffprobe, probeArgs(url, headers)))
        val indexes = pickManifestStreams(streams, maxHeight, audioOnly)
        if (indexes.isEmpty()) throw IOException("no streams in manifest")
        run(ffmpeg, manifestArgs(url, headers, indexes, out.toString())) { line -> progressBytes(line)?.let(onProgress) }
    }

    /** Runs [cmd], feeding stdout lines to [onLine]; returns stdout. Cancelling kills the process. */
    private suspend fun run(cmd: String, args: List<String>, onLine: (String) -> Unit = {}): String {
        val proxy = currentCoroutineContext()[RelayContext]?.proxy?.url ?: bridgeUrl()
        return withContext(ioDispatcher) {
            val p = ProcessBuilder(listOf(cmd) + args).apply { environment().throughProxy(proxy) }.start()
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

// why: ffmpeg reads http_proxy for http and https alike; the environment keeps the proxy's password out of the process list
private fun MutableMap<String, String>.throughProxy(url: String?) {
    url ?: return
    listOf("http_proxy", "https_proxy", "HTTP_PROXY", "HTTPS_PROXY").forEach { put(it, url) }
    listOf("no_proxy", "NO_PROXY").forEach { remove(it) }
}
