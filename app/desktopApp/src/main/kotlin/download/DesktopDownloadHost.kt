package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.pickManifestStreams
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
import java.util.Locale

class DesktopDownloadHost(
    private val dataDir: File,
    private val metered: StateFlow<Boolean>,
    private val network: AppNetwork,
    private val ffmpeg: String = "ffmpeg",
    private val ffprobe: String = "ffprobe",
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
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
        val relay = currentCoroutineContext()[RelayContext]?.proxy
        DownloadBridge(network.okHttp(relay)) { hop -> requestHeadersFor(hop, headers) }.use { bridge ->
            val input = bridge.url(url)
            var errors = ""
            var probe = try {
                run(ffprobe, probeArgs(input), bridge.address, onErrors = { errors = it })
            } catch (e: IOException) {
                if (!refusesSegmentNames(errors)) throw e
                ""
            }
            // why: of a master playlist ffprobe may refuse every segment, list no stream and still exit with 0
            val anySegmentName = refusesSegmentNames(errors)
            if (anySegmentName) probe = run(ffprobe, probeArgs(input, anySegmentName), bridge.address)
            val indexes = pickManifestStreams(parseProbe(probe), maxHeight, audioOnly)
            if (indexes.isEmpty()) throw IOException("no streams in manifest")
            val apart = isDash(probe)
            bridge.startSaving(tracksEndApart = apart)
            try {
                run(ffmpeg, manifestArgs(input, indexes, out.toString(), apart, anySegmentName), bridge.address) { line ->
                    progressBytes(line)?.let { bytes ->
                        // why: ffmpeg has its streams before it writes the head of the file
                        if (bytes > 0) bridge.streamsChosen()
                        onProgress(bytes)
                    }
                }
            } catch (e: IOException) {
                throw bridge.lost ?: e
            }
            // why: ffmpeg skips a segment it could not get and exits with 0, and a damaged file is worse than a failed download
            bridge.finish()?.let { throw it }
        }
    }

    /** Runs [cmd], which connects through [proxy] when it is set, feeding stdout lines to [onLine] and stderr to [onErrors]; returns stdout. Cancelling kills the process. */
    private suspend fun run(cmd: String, args: List<String>, proxy: String? = null, onErrors: (String) -> Unit = {}, onLine: (String) -> Unit = {}): String = withContext(ioDispatcher) {
        val p = ProcessBuilder(listOf(cmd) + args).apply { proxy?.let { environment().throughProxy(it) } }.start()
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
                val err = async { p.errorStream.bufferedReader().readText() }
                val sb = StringBuilder()
                p.inputStream.bufferedReader().forEachLine {
                    sb.appendLine(it)
                    onLine(it)
                }
                val code = p.waitFor()
                killer.cancel()
                val errors = err.await()
                onErrors(errors)
                // why: the row keeps the message, and only its end says why
                if (code != 0) throw IOException("$cmd exited $code: ${errors.takeLast(2000)}")
                sb.toString()
            }
        } catch (e: IOException) {
            // why: the kill closes the process streams under a reader still inside read(), so a cancelled run would fail with "Stream closed" instead of cancelling
            ensureActive()
            throw e
        }
    }
}

// why: ffmpeg opens a host in no_proxy past http_proxy; the environment keeps the bridge's password out of the process list
private fun MutableMap<String, String>.throughProxy(url: String) {
    keys.removeIf { it.lowercase(Locale.ROOT) in setOf("http_proxy", "no_proxy") }
    put("http_proxy", url)
}
