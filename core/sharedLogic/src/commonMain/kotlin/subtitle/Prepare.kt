package io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha1Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.fileUriPath
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.primary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.parseVttCues
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path
import okio.Path.Companion.toPath
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * [subs] made readable for [readable]: a track whose declared or URL format is readable passes through untouched (format filled in);
 * any other is read (local path, `file://`, or HTTP GET with [headers]), converted by forEngine and written to [dir] as
 * `<sha1(url)>.<ext>` (reused when it exists); on any failure the original track passes through. At most [parallelism] at a time, and
 * [timeoutMillis] for all of them: playback waits for this, so a track not ready by then passes through. Tracks in the languages of [first]
 * are taken up before the others, in the order of [first]; the returned list keeps the order of [subs].
 */
public suspend fun prepareSubtitles(
    subs: List<Subtitle>,
    headers: Map<String, String>,
    readable: Set<SubtitleFormat>,
    http: HttpClient,
    dir: Path,
    parallelism: Int = 4,
    timeoutMillis: Long = 5_000,
    io: CoroutineDispatcher = Dispatchers.IO,
    first: List<String> = emptyList(),
): List<Subtitle> {
    val gate = Semaphore(parallelism)
    // why: the timeouts below end together, and the one that frees a permit first must not let a late track start
    val deadline = TimeSource.Monotonic.markNow() + timeoutMillis.milliseconds
    val wanted = first.mapNotNull { primary(it)?.ifEmpty { null } }
    val queue = subs.indices.sortedBy { i -> wanted.indexOf(primary(subs[i].language)).let { if (it < 0) wanted.size else it } }
    return coroutineScope {
        val prepared = queue.associateWith { i ->
            val s = subs[i]
            // why: undispatched, each asks the gate for its permit before the next starts, and the gate serves them in that order
            async(start = CoroutineStart.UNDISPATCHED) {
                val known = resolveSubtitleFormat(s.format, s.url, null)?.takeIf { it in readable }
                known?.let { s.withFormat(it) }
                    ?: withTimeoutOrNull(timeoutMillis) { gate.withPermit { if (deadline.hasPassedNow()) null else withContext(io) { prepareOne(s, headers, readable, http, dir) } } }
                    ?: s
            }
        }
        subs.indices.map { prepared.getValue(it) }.awaitAll()
    }
}

/** The lines of [s], read as [prepareSubtitles] reads a track; empty when it cannot be read or converted within [timeoutMillis]. */
internal suspend fun subtitleCues(s: Subtitle, headers: Map<String, String>, http: HttpClient, io: CoroutineDispatcher, timeoutMillis: Long = 10_000): List<TranscriptCue> = withContext(io) {
    // why: user-triggered (an item playing); captions that cannot be read are no captions, whatever the server or the parser throws on them
    runCatchingExceptions { withTimeoutOrNull(timeoutMillis) { parseVttCues(forEngine(read(s.url, headers, http), s.format, s.url, emptySet()).text) } }.getOrNull().orEmpty()
}

private fun Subtitle.withFormat(f: SubtitleFormat) = copy(format = f.name.lowercase())

private suspend fun prepareOne(
    s: Subtitle,
    headers: Map<String, String>,
    readable: Set<SubtitleFormat>,
    http: HttpClient,
    dir: Path,
): Subtitle {
    val fs = systemFileSystem()
    val cached = dir / (sha1(s.url) + ".vtt")
    if (fs.metadataOrNull(cached)?.isRegularFile == true) return s.copy(url = cached.toString(), format = "vtt")
    // why: user-triggered (a video playing); a track that cannot be read, converted or stored plays as it is, whatever the server or the parser throws on it
    return runCatchingExceptions {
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
                val _ = runCatching { fs.delete(tmp, mustExist = false) }
            }
            s.copy(url = cached.toString(), format = "vtt")
        }
    }.getOrDefault(s)
}

// why: a subtitle is a few hundred KB at most; a larger body is a mistake or an attack and must not be read whole into memory
private const val MAX_SUBTITLE_BYTES = 10L * 1024 * 1024

private fun readLocal(f: Path): String {
    val fs = systemFileSystem()
    check((fs.metadata(f).size ?: 0L) <= MAX_SUBTITLE_BYTES) { "subtitle file too large" }
    return fs.read(f) { readUtf8() }
}

private suspend fun read(url: String, headers: Map<String, String>, http: HttpClient): String = when {
    url.startsWith("file:") -> readLocal(fileUriPath(url).toPath())
    !url.contains("://") -> readLocal(url.toPath())
    else -> checkNotNull(http.getCapped(url, MAX_SUBTITLE_BYTES, headers)) { "subtitle too large" }.decodeToString()
}

private fun sha1(s: String) = sha1Of(s.encodeToByteArray()).toHexString()
