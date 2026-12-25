package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestFetcher
import okio.Path
import java.io.File
import java.nio.file.Files

/**
 * A download host over [locations], or over "a" and "b" (named "SD") under a directory, that records instead of working: [mux] concatenates the two files and notes the
 * pair in [muxed]; with [manifestsOn] the manifest fetcher writes a one-line stand-in and notes it in [fetched], without
 * it the host has no manifest support. [metered] flips [unmetered]; [onUnmetered] runs on each ask.
 */
public class FakeDownloadHost(
    private val locations: List<DownloadLocation> = listOf(DownloadLocation(Files.createTempDirectory("tyba-test-dl").toString())),
    manifestsOn: Boolean = false,
) : DownloadHost {
    public constructor(dir: File, manifestsOn: Boolean = false) :
        this(listOf(DownloadLocation(File(dir, "a").path), DownloadLocation(File(dir, "b").path, "SD")), manifestsOn)

    public var metered: Boolean = false
    override var systemDownloads: FakeSystemDownloads? = null
    public var onUnmetered: () -> Unit = {}
    public val muxed: MutableList<Pair<Path, Path>> = mutableListOf()
    public val fetched: MutableList<String> = mutableListOf()

    override fun locations(): List<DownloadLocation> = locations

    /** What each folder's volume has left; a folder not in it is one the system does not tell about. */
    public val free: MutableMap<Path, Long> = mutableMapOf()
    override suspend fun freeBytes(folder: Path): Long? = free[folder]
    override fun unmetered(): Boolean {
        onUnmetered()
        return !metered
    }
    override val muxExtension: String = "mkv"

    override suspend fun mux(video: Path, audio: Path, out: Path) {
        muxed += video to audio
        out.toFile().writeBytes(video.toFile().readBytes() + audio.toFile().readBytes())
    }

    override val manifests: ManifestFetcher? = if (!manifestsOn) {
        null
    } else {
        ManifestFetcher { url, _, maxHeight, audioOnly, out, _ ->
            val s = "manifest:$url:$maxHeight:$audioOnly"
            fetched += s
            out.toFile().writeText(s)
        }
    }
}
