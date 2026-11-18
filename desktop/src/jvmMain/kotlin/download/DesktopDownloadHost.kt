package io.gitlab.marcosfariasdev.tyba.desktop.download

import io.gitlab.marcosfariasdev.tyba.core.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocation
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

class DesktopDownloadHost(
    private val dataDir: File,
    private val ffmpeg: String = "ffmpeg",
    private val ffprobe: String = "ffprobe",
) : DownloadHost {
    override fun locations() = listOf(
        DownloadLocation(File(dataDir, "downloads").absolutePath),
        // shortcut: assumes ~/Videos like the screenshot path; a localized XDG_VIDEOS_DIR is not read, upgrade if users ask
        DownloadLocation(File(System.getProperty("user.home"), "Videos/tyba").absolutePath),
    )

    // shortcut: NetworkManager's metered flag is not read, so Wi-Fi-only archives always run on desktop; read it over D-Bus if users ask
    override fun unmetered() = true

    override val muxExtension = "mkv"
    override val supportsManifests = true

    override suspend fun mux(video: File, audio: File, out: File) {
        run(ffmpeg, muxArgs(video.path, audio.path, out.path))
    }

    override suspend fun fetchManifest(
        url: String,
        headers: Map<String, String>,
        maxHeight: Int?,
        audioOnly: Boolean,
        out: File,
        onProgress: (bytes: Long) -> Unit,
    ) {
        val streams = parseProbe(run(ffprobe, probeArgs(url, headers)))
        val indexes = pickManifestStreams(streams, maxHeight, audioOnly)
        if (indexes.isEmpty()) throw IOException("no streams in manifest")
        run(ffmpeg, manifestArgs(url, headers, indexes, out.path)) { line -> progressBytes(line)?.let(onProgress) }
    }

    /** Runs [cmd], feeding stdout lines to [onLine]; returns stdout. Cancelling kills the process. */
    private suspend fun run(cmd: String, args: List<String>, onLine: (String) -> Unit = {}): String {
        val job = currentCoroutineContext().job
        return withContext(Dispatchers.IO) {
            val p = ProcessBuilder(listOf(cmd) + args).start()
            job.invokeOnCompletion { if (p.isAlive) p.destroyForcibly() }
            coroutineScope {
                val err = async { p.errorStream.bufferedReader().readText().takeLast(2000) }
                val sb = StringBuilder()
                p.inputStream.bufferedReader().forEachLine { sb.appendLine(it); onLine(it) }
                val code = p.waitFor()
                val tail = err.await()
                if (code != 0) throw IOException("$cmd exited $code: $tail")
                sb.toString()
            }
        }
    }
}
