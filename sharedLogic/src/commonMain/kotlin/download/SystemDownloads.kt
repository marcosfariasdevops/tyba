package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.requestHeadersFor
import io.ktor.client.HttpClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select
import okio.Path
import okio.buffer
import okio.use

private const val OK = 200
private const val PARTIAL_CONTENT = 206

private val CONTENT_RANGE = Regex("""bytes (\d+)-\d+/(\d+)""")

// why: the system follows a redirect with every header it was given, so what would tell another site who the person is stays with the app
private val HEADERS_ANY_SITE_MAY_SEE = setOf("user-agent", "referer", "origin", "accept", "accept-language")

/** A file at [url] whose first bytes are in [part]; [headers] are all it needs. [unmeteredOnly] keeps it off mobile data. */
public data class RestOfFile(val url: String, val headers: Map<String, String>, val part: Path, val unmeteredOnly: Boolean)

/**
 * Downloads that a process of the system's makes, which go on while the app is suspended (iOS). They connect directly and follow redirects by
 * themselves, so they get only what may take that way: never a file that goes through a relay, a proxy, a tunnel or the app's own DNS.
 */
public interface SystemDownloads {
    /** True while the app is off the screen, where its own requests soon stop, and the app's route is direct. */
    public val wanted: StateFlow<Boolean>

    /** True while the system fetches a file of the download that [base] names. */
    public fun isFetching(base: String): Boolean

    /** Waits for what the system still fetches into [part], from an earlier run of the app too. True when [part] is whole by then; false when the caller has to fetch it, and only the caller writes it from here on. */
    public suspend fun join(part: Path, onProgress: (done: Long, total: Long?) -> Unit): Boolean

    /** Has the system fetch [rest] and waits. True when the part is whole; false when the route changed and the app has to go on itself. Throws IOException when it failed. Cancelling stops it. */
    public suspend fun fetch(rest: RestOfFile, onProgress: (done: Long, total: Long?) -> Unit): Boolean

    /** Stops what the system fetches into [part]. */
    public suspend fun stop(part: Path)
}

/** Fetches whole files with [http], and hands them to [system] while the app is off the screen. [direct]: no relay is in between. */
internal class FileFetch(private val http: HttpClient, private val system: SystemDownloads? = null, private val direct: Boolean = true, private val unmeteredOnly: Boolean = false) {
    /** [fetchTo], which goes on in the system's own process while the app is off the screen, when the file may. */
    suspend fun to(part: Path, url: String, headers: Map<String, String>, onProgress: (done: Long, total: Long?) -> Unit): Long {
        val system = system ?: return fetchTo(http, url, headers, part, onProgress = onProgress)
        if (!direct) {
            system.stop(part)
            return fetchTo(http, url, headers, part, onProgress = onProgress)
        }
        if (system.join(part, onProgress)) return part.size()
        while (true) {
            val (length, rest) = untilWanted(system, part, url, headers, onProgress)
            if (length != null) return length
            if (rest != null && system.fetch(rest, onProgress)) return part.size()
        }
    }

    /** The length of the file once it is whole; or what the system has to fetch, when it is [SystemDownloads.wanted] first. */
    private suspend fun untilWanted(system: SystemDownloads, part: Path, url: String, headers: Map<String, String>, onProgress: (Long, Long?) -> Unit): Pair<Long?, RestOfFile?> = coroutineScope {
        val rest = CompletableDeferred<RestOfFile>()
        val own = async {
            fetchTo(http, url, headers, part, onAnswer = { address, total -> if (total != null) restOf(address, headers, part)?.let(rest::complete) }, onProgress = onProgress)
        }
        val leave = async {
            rest.await().also { system.wanted.first { it } }
        }
        select {
            own.onAwait { length ->
                leave.cancel()
                length to null
            }
            leave.onAwait { it ->
                own.cancelAndJoin()
                // why: it may have ended just before it was cancelled, and there is no rest of a whole file to ask for
                (part.size().takeIf { size -> size == knownTotal(part) }) to it
            }
        }
    }

    private fun restOf(address: String, headers: Map<String, String>, part: Path): RestOfFile? {
        val sent = requestHeadersFor(address, headers)
        val allowed = address.startsWith("https://", ignoreCase = true) && sent.keys.all { it.lowercase() in HEADERS_ANY_SITE_MAY_SEE }
        return if (allowed) RestOfFile(address, sent, part, unmeteredOnly) else null
    }
}

/** The full size of the file whose first bytes are in [part]; null when it was never told. */
internal fun knownTotal(part: Path): Long? = totalFile(part).takeIf { it.exists() }?.readText()?.trim()?.toLongOrNull()

/** What a server answered the request for a file from the byte [from] on: its [status] and its Content-Range header. */
internal data class RestAnswer(val from: Long, val status: Int, val contentRange: String?)

/**
 * Puts [fetched], the body of [answer], behind the bytes in [part], or in their place when the server sent the whole file. False, with [part] as
 * it was, when they are not the parts of one file.
 */
internal fun putRest(part: Path, fetched: Path, answer: RestAnswer): Boolean {
    // why: a download that was deleted meanwhile has no size on record, and one that began again another start
    val total = knownTotal(part) ?: return false
    return when (answer.status) {
        PARTIAL_CONTENT -> {
            val (from, size) = answer.contentRange?.trim()?.let(CONTENT_RANGE::matchEntire)?.destructured ?: return false
            if (from.toLong() != answer.from || size.toLong() != total || part.size() != answer.from || fetched.size() != total - answer.from) return false
            fetched.openSource().use { source -> part.openSink(append = true).buffer().use { it.writeAll(source) } }
            true
        }

        // why: the system reports a body that is shorter than announced as an error, so this one is whole
        OK -> fetched.size() > 0 && fetched.renameOver(part).also { if (it) totalFile(part).writeText(part.size().toString()) }

        else -> false
    }
}
