package io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha1Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import java.net.URI

/**
 * [subs] made readable for [readable]: a track whose declared or URL format is readable passes through untouched (format filled in);
 * any other is read (local path, `file://`, or HTTP GET with [headers]), converted by forEngine and written to [dir] as
 * `<sha1(url)>.<ext>` (reused when it exists); on any failure the original track passes through. At most [parallelism] at a time, [timeoutMillis] each.
 */
public suspend fun prepareSubtitles(
    subs: List<Subtitle>,
    headers: Map<String, String>,
    readable: Set<SubtitleFormat>,
    http: HttpClient,
    dir: Path,
    parallelism: Int = 4,
    timeoutMillis: Long = 10_000,
    io: CoroutineDispatcher = Dispatchers.IO,
): List<Subtitle> {
    val gate = Semaphore(parallelism)
    return coroutineScope {
        subs.map { s -> async { gate.withPermit { withContext(io) { prepareOne(s, headers, readable, http, dir, timeoutMillis) } } } }.awaitAll()
    }
}

private fun Subtitle.withFormat(f: SubtitleFormat) = copy(format = f.name.lowercase())

private suspend fun prepareOne(
    s: Subtitle,
    headers: Map<String, String>,
    readable: Set<SubtitleFormat>,
    http: HttpClient,
    dir: Path,
    timeoutMillis: Long,
): Subtitle {
    resolveSubtitleFormat(s.format, s.url, null)?.takeIf { it in readable }?.let { return s.withFormat(it) }
    val fs = FileSystem.SYSTEM
    val cached = dir / (sha1(s.url) + ".vtt")
    if (fs.metadataOrNull(cached)?.isRegularFile == true) return s.copy(url = cached.toString(), format = "vtt")
    return try {
        withTimeoutOrNull(timeoutMillis) {
            val text = read(s.url, headers, http)
            val sniffed = resolveSubtitleFormat(s.format, s.url, text)
            if (sniffed != null && sniffed in readable) {
                s.withFormat(sniffed)
            } else {
                fs.createDirectories(dir)
                // why: an interrupted write must never leave a truncated file that the cache check would reuse
                val tmp = dir / (cached.name + ".tmp")
                try {
                    fs.write(tmp) { writeUtf8(forEngine(text, s.format, s.url, readable).text) }
                    fs.atomicMove(tmp, cached)
                } finally {
                    runCatching { fs.delete(tmp, mustExist = false) }
                }
                s.copy(url = cached.toString(), format = "vtt")
            }
        } ?: s
    } catch (e: CancellationException) {
        throw e
    } catch (ignored: Exception) {
        s
    }
}

// why: a subtitle is a few hundred KB at most; a larger body is a mistake or an attack and must not be read whole into memory
private const val MAX_SUBTITLE_BYTES = 10L * 1024 * 1024

private fun readLocal(f: Path): String {
    check((FileSystem.SYSTEM.metadata(f).size ?: 0L) <= MAX_SUBTITLE_BYTES) { "subtitle file too large" }
    return FileSystem.SYSTEM.read(f) { readUtf8() }
}

// why: only a plain absolute file: URI names a local file, as with File(URI)
private fun fileUriPath(url: String): Path {
    val uri = URI(url)
    require(uri.scheme.equals("file", ignoreCase = true) && !uri.isOpaque && uri.rawAuthority == null && uri.rawQuery == null && uri.rawFragment == null && uri.path.startsWith("/")) { "not a file URI" }
    return uri.path.toPath()
}

private suspend fun read(url: String, headers: Map<String, String>, http: HttpClient): String = when {
    url.startsWith("file:") -> readLocal(fileUriPath(url))
    !url.contains("://") -> readLocal(url.toPath())
    else -> checkNotNull(http.getCapped(url, MAX_SUBTITLE_BYTES, headers)) { "subtitle too large" }.decodeToString()
}

private fun sha1(s: String) = sha1Of(s.encodeToByteArray()).toHexString()
