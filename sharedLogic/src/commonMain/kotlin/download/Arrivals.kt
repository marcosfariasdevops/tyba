package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import okio.IOException

// why: FFmpeg counts one segment too many when a DASH template gives a duration, and a track may end a little before the others
private const val MAX_SEGMENTS_PAST_THE_END = 2

private val PLAYLIST_ENTRY = Regex("""(?m)^[ \t]*([^#\s].*)$|[:,]URI="([^"]+)"""")
private val COUNTED_TEMPLATE = Regex("""<SegmentTemplate[^>]*\sduration=""")
private val LAST_NUMBER = Regex("""\d+(?=\D*$)""")

/**
 * What arrived of one manifest download, from the requests FFmpeg made, first to read the manifest's streams and then to save them. FFmpeg
 * skips a segment it cannot get and ends well, so [lost] is what tells that the file has a hole.
 *
 * Every address comes in one form, the one [resolve] gives a reference it finds in the manifest at a base; null when that is no address.
 */
public class Arrivals(private val resolve: (base: String, reference: String) -> String?) {
    private val lock = newLock()
    private val variants = mutableSetOf<String>()
    private val givenUp = mutableSetOf<String>()
    private val pastTheEnd = mutableMapOf<String, MutableSet<String>>()
    private var counted = false
    private var saving = false
    private var firstLoss: IOException? = null

    /** What this download lost since [startSaving]; null while nothing is missing. */
    public val lost: IOException? get() = lock.withLock { firstLoss }

    /** To call once the streams are known, before FFmpeg saves them: what failed until now lost nothing. */
    public fun startSaving(): Unit = lock.withLock { saving = true }

    /** FFmpeg leaves a variant out when its playlist is missing, so one it did not get while it read the streams stays missing and their numbers stay the same. */
    public fun isGivenUp(url: String): Boolean = lock.withLock { saving && url in givenUp }

    /** [manifest] came from [url]. */
    public fun read(url: String, manifest: String): Unit = lock.withLock {
        counted = counted || COUNTED_TEMPLATE.containsMatchIn(manifest)
        if ("#EXT-X-STREAM-INF" in manifest) PLAYLIST_ENTRY.findAll(manifest).forEach { entry -> resolve(url, (entry.groupValues[1] + entry.groupValues[2]).trim())?.let(variants::add) }
    }

    /** The server had an answer at [url], or named the address [redirect] instead. */
    public fun came(url: String, redirect: String?): Unit = lock.withLock {
        if (redirect != null && url in variants) variants += redirect
        if (saving && track(url) in pastTheEnd) lose(url, "left out a segment")
    }

    /** [url] did not arrive whole. [missing]: the server answered, and has nothing there. */
    public fun failed(url: String, why: String, missing: Boolean = false): Unit = lock.withLock {
        when {
            !saving -> if (url in variants) givenUp += url
            !missing || !counted || pastTheEnd.getOrPut(track(url), ::mutableSetOf).apply { add(url) }.size > MAX_SEGMENTS_PAST_THE_END -> lose(url, why)
        }
    }

    private fun lose(url: String, why: String) {
        // why: the item keeps the message, and a path or a query may hold a token
        val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringAfterLast('@').removeSuffix(":443")
        firstLoss = firstLoss ?: IOException("a part of the media did not arrive: $host $why")
    }

    /** The address without the segment number, the last one in its file name. The query stays, since it may be all that tells two tracks apart. */
    private fun track(url: String): String {
        val path = url.substringBefore('?')
        val name = path.substringAfterLast('/')
        return path.removeSuffix(name) + LAST_NUMBER.replace(name.substringBeforeLast('.'), "") + url.removePrefix(path)
    }
}
