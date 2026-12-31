package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha1Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.STORED_AS_IS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.forEngine
import io.ktor.client.HttpClient
import okio.Path
import okio.Path.Companion.toPath

/** What a finished fetch wrote: the media file and the subtitles kept (urls are local paths). */
internal data class Artifact(val file: Path, val subtitles: List<Subtitle>)

internal class ArtifactFetcher(private val http: HttpClient, private val host: DownloadHost) {
    /** Writes [choice] of [streams] into [dir] as `<base>.<ext>`: fetches into `<base>.part` (resuming), or video+audio parts then mux, or the manifest; then the subtitles [subtitleChoice] picks (converted, else kept with a fallback suffix); then renames the part. [choice] is never Unavailable. */
    suspend fun fetch(
        choice: DownloadChoice,
        streams: Streams,
        audioOnly: Boolean,
        dir: Path,
        base: String,
        subtitleChoice: SubtitleChoice,
        files: FileFetch = FileFetch(http),
        subtitles: HttpClient = http,
        onProgress: (done: Long, total: Long?) -> Unit,
    ): Artifact {
        val part = dir / "$base.part"
        val ext = when (choice) {
            is DownloadChoice.Single -> {
                files.to(part, choice.stream.url, streams.playerHeaders, onProgress)
                fileExtension(choice.stream)
            }

            is DownloadChoice.Separate -> {
                val v = dir / "$base.video.part"
                val a = dir / "$base.audio.part"
                var vd = 0L
                var vt: Long? = null
                var ad = 0L
                var at: Long? = null
                files.to(v, choice.video.url, streams.playerHeaders) { d, t ->
                    vd = d
                    vt = t
                    onProgress(vd + ad, vt?.let { x -> at?.let { x + it } })
                }
                files.to(a, choice.audio.url, streams.playerHeaders) { d, t ->
                    ad = d
                    at = t
                    onProgress(vd + ad, vt?.let { x -> at?.let { x + it } })
                }
                host.mux(v, a, part)
                v.deleteQuietly()
                a.deleteQuietly()
                totalFile(v).deleteQuietly()
                totalFile(a).deleteQuietly()
                host.muxExtension
            }

            is DownloadChoice.Manifest -> {
                checkNotNull(host.manifests) { "manifest download needs a host that fetches manifests" }.fetch(choice.stream.url, streams.playerHeaders, choice.maxHeight, audioOnly, part) { onProgress(it, null) }
                host.muxExtension
            }

            DownloadChoice.Unavailable -> error("unreachable")
        }
        val subs = saveSubtitles(pickSubtitles(streams.subtitles, subtitleChoice), streams.playerHeaders, dir, base, subtitles)
        val file = dir / "$base.$ext"
        file.deleteQuietly()
        check(part.renameOver(file)) { "Cannot write $file" }
        totalFile(part).deleteQuietly()
        return Artifact(file, subs)
    }

    /**
     * Writes each of [wanted] into [dir] as `<base>.<language>.<ext>` (converted, else kept with a fallback suffix) and answers those written. A language
     * in [taken], or written already, is numbered, so no file is written over another.
     */
    suspend fun saveSubtitles(wanted: List<Subtitle>, headers: Map<String, String>, dir: Path, base: String, client: HttpClient, taken: Set<String> = emptySet()): List<Subtitle> {
        val used = taken.toMutableSet()
        return wanted.mapNotNull { s ->
            runCatchingExceptions {
                val tag = s.language.replace(Regex("[^A-Za-z0-9-]"), "_")
                val lang = generateSequence(1) { it + 1 }.map { if (it == 1) tag else "$tag.$it" }.first { used.add(it) }
                val sub = dir / "$base.$lang.sub.part"
                sub.deleteQuietly()
                totalFile(sub).deleteQuietly()
                fetchTo(client, s.url, headers, sub)
                // shortcut: a 10 MiB cap, no streaming; real subtitles are far smaller
                if (sub.size() > 10L shl 20) {
                    sub.deleteQuietly()
                    totalFile(sub).deleteQuietly()
                    return@runCatchingExceptions null
                }
                // why: a converter parses text from the source, and one that cannot read it leaves the subtitle as it came
                val out = runCatchingExceptions { forEngine(sub.readText(), s.format, s.url, STORED_AS_IS) }.getOrNull()
                if (out != null) {
                    val f = dir / "$base.$lang.${out.format.extension}"
                    f.deleteQuietly()
                    f.writeText(out.text)
                    sub.deleteQuietly()
                    totalFile(sub).deleteQuietly()
                    s.copy(url = f.toString(), format = out.format.name.lowercase())
                } else {
                    val suffix = s.url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "")
                        .takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) } ?: "vtt"
                    val f = dir / "$base.$lang.$suffix"
                    f.deleteQuietly()
                    check(sub.renameOver(f)) { "Cannot write $f" }
                    totalFile(sub).deleteQuietly()
                    s.copy(url = f.toString())
                }
            }.getOrNull()
        }
    }

    /** Deletes what [fetch] wrote (the row was cancelled meanwhile). */
    fun discard(a: Artifact) {
        a.file.deleteQuietly()
        a.subtitles.forEach { it.url.toPath().deleteQuietly() }
    }
}

// why: file names are capped at 255 bytes and the base also carries a hash, language, ".video.part.total" and the like
private const val MAX_TITLE_BYTES = 150

private fun String.truncateUtf8(maxBytes: Int): String {
    var bytes = 0
    var end = 0
    while (end < length) {
        val c = this[end]
        val pair = c.isHighSurrogate() && end + 1 < length && this[end + 1].isLowSurrogate()
        bytes += when {
            c.code < 0x80 -> 1
            c.code < 0x800 -> 2
            pair -> 4
            else -> 3
        }
        if (bytes > maxBytes) break
        end += if (pair) 2 else 1
    }
    return substring(0, end)
}

internal fun fileBase(e: DownloadEntry): String {
    val title = e.title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "_").trim().truncateUtf8(MAX_TITLE_BYTES)
    val hash = sha1Of(e.key.encodeToByteArray()).toHexString().take(8)
    return "$title [$hash]"
}
