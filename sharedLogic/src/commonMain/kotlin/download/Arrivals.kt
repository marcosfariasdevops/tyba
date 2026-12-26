package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import okio.IOException

// why: FFmpeg counts one segment too many when a DASH template gives a duration, and a track may end a little before the others
private const val MAX_SEGMENTS_PAST_THE_END = 2

// why: the answers that say there is no such segment; others (a signed address that ran out, a server that fails) may say it of one that is there
private val NOT_THERE = setOf(404, 410)

private val PLAYLIST_ENTRY = Regex("""(?m)^[ \t]*([^#\s].*)$|[:,]URI="([^"]+)"""")
private val COUNTED_TEMPLATE = Regex("""<SegmentTemplate[^>]*\sduration=|<S\s[^>]*\br=["']-1["']""")
private val LAST_NUMBER = Regex("""\d+(?=\D*$)""")

/** One playlist of a master, or one track of a DASH manifest, and what came of it while FFmpeg saved. */
private class Track(
    /** How many segments it has, null when nobody said. */
    val size: Int?,
    /** Whether FFmpeg counts its segments from a length, so that some of the last may not exist. */
    val counted: Boolean = false,
    /** The segments, when the manifest lists them. */
    val segments: Set<String>? = null,
) {
    private val places = mutableMapOf<String, Int>()
    private val missing = mutableSetOf<Int>()
    private var lastCame = -1

    /** Whether FFmpeg asked for more of it once it had chosen its streams. */
    var isSaved = false

    /** Whether a segment of it came since a track last turned out to end early. */
    var wentOn = false

    /** What it lacks for sure. */
    var loss: IOException? = null

    /** What it lacks unless it ends before the others. */
    var end: IOException? = null

    /** Whether FFmpeg asked for all of it, which it may do before it chooses when there is little. */
    val isRead: Boolean get() = size == null || places.size >= size

    /** The place of the segment at [address], as FFmpeg asks for them in order. */
    private fun place(address: String): Int = if (segments == null || address in segments) places.getOrPut(address) { places.size } else -1

    /** Whether FFmpeg asks for the segment at [address] though the manifest has fewer. */
    fun isPastTheEnd(address: String): Boolean = place(address) >= (if (counted && size != null) size else Int.MAX_VALUE)

    /** The segment at [address] came. False when an earlier one had not. */
    fun came(address: String): Boolean {
        lastCame = maxOf(lastCame, place(address))
        return missing.none { it < lastCame }
    }

    /** There is no segment at [address]. How many are missing at the end by now. */
    fun lacks(address: String): Int {
        missing += place(address)
        return missing.count { it > lastCame }
    }
}

/** The [Track] a playlist, at [playlist], lists an address for; null when several do. */
private class Listed(val playlist: String, val track: Track?)

/**
 * What arrived of one manifest download, from the requests FFmpeg made, first to read the manifest's streams and then to save them. FFmpeg
 * skips a segment it cannot get and ends well, so this is what tells that the file has a hole.
 *
 * FFmpeg also opens every variant and track to see what is in it, then reads on only those it saves. So what one of them lacks counts once
 * FFmpeg asks for more of it after [streamsChosen], or has asked for all of it.
 *
 * Every address comes in one form, the one [resolve] gives a reference it finds in the manifest at a base; null when that is no address.
 */
public class Arrivals(private val resolve: (base: String, reference: String) -> String?) {
    private val lock = newLock()
    private val variants = mutableSetOf<String>()
    private val givenUp = mutableSetOf<String>()
    private val redirects = mutableMapOf<String, String>()
    private val listed = mutableMapOf<String, Listed>()
    private val dash = mutableMapOf<Triple<String, Int?, Boolean>, DashSegments>()
    private val tracks = mutableMapOf<String, Track>()
    private var counted = false
    private var saving = false
    private var chosen = false
    private var tracksEndApart = false
    private var firstLoss: IOException? = null

    /** What this download lost since [startSaving]; null while nothing is known to be missing. */
    public val lost: IOException? get() = lock.withLock { firstLoss }

    /**
     * To call once the streams are known, before FFmpeg saves them: what failed until now lost nothing. [tracksEndApart]: FFmpeg reads each
     * track of a DASH manifest by itself. In one read it ends all of them with the first, so a track that ends early would cut the others off.
     */
    public fun startSaving(tracksEndApart: Boolean = false): Unit = lock.withLock {
        saving = true
        this.tracksEndApart = tracksEndApart
    }

    /** To call once FFmpeg writes: from here on it asks only for what it saves. */
    public fun streamsChosen(): Unit = lock.withLock { chosen = true }

    /** What the file lacks, to call when FFmpeg has ended well. */
    public fun finish(): IOException? = lock.withLock {
        val short = tracks.values.filter { it.end != null && (it.isSaved || it.isRead) }
        // why: with no track that goes on to the end, the media itself may be cut off. A short download may be over before FFmpeg says that it
        // chose, and a track of a segment or two, such as subtitles, is at its end from the start
        val isWhole = tracks.values.any { it.end == null && (it.size == null || it.size > MAX_SEGMENTS_PAST_THE_END) && (it.isSaved || (it.size != null && it.isRead && it.wentOn)) }
        if (firstLoss == null && !isWhole) firstLoss = short.firstOrNull()?.end
        firstLoss
    }

    /** FFmpeg leaves a variant out when its playlist is missing, so one it did not get while it read the streams stays missing and their numbers stay the same. */
    public fun isGivenUp(url: String): Boolean = lock.withLock { saving && url in givenUp }

    /** [manifest] came from [url]. */
    public fun read(url: String, manifest: String): Unit = lock.withLock {
        counted = counted || COUNTED_TEMPLATE.containsMatchIn(manifest)
        when {
            "#EXT-X-STREAM-INF" in manifest -> PLAYLIST_ENTRY.findAll(manifest).forEach { entry -> resolve(url, (entry.groupValues[1] + entry.groupValues[2]).trim())?.let(variants::add) }

            // why: FFmpeg reads the manifest again to save, and its addresses may have changed since. A playlist that goes on has no end to ask for
            saving && url in variants && "#EXT-X-ENDLIST" in manifest -> list(url, manifest)

            saving && "<MPD" in manifest -> dashSegments(manifest).forEach { dash[Triple(it.template, it.size, it.counted)] = it }
        }
    }

    private fun list(playlist: String, manifest: String) {
        val entries = PLAYLIST_ENTRY.findAll(manifest).toList()
        fun addresses(group: Int) = entries.mapNotNull { entry -> entry.groupValues[group].trim().ifEmpty { null }?.let { resolve(playlist, it) } }.toSet()
        val segments = addresses(1)
        val track = listed.values.firstOrNull { it.playlist == playlist && it.track?.segments == segments }?.track ?: Track(segments.size, segments = segments)
        for (address in segments + addresses(2)) {
            listed[address] = Listed(playlist, track.takeIf { listed[address].let { before -> before == null || before.playlist == playlist } })
        }
    }

    /** The server had an answer at [url], or named the address [redirect] instead. */
    public fun came(url: String, redirect: String?): Unit = lock.withLock {
        if (redirect != null) {
            if (url in variants) variants += redirect
            redirects[redirect] = redirects[url] ?: url
        } else if (saving) {
            val (track, address) = find(url) ?: return@withLock
            track.wentOn = true
            if (!track.came(address)) track.loss = track.loss ?: loss(url, "left out a segment")
            judge(track)
        }
    }

    /** The server answered [url] with the error [status]. */
    public fun refused(url: String, status: Int): Unit = lock.withLock { lose(url, "answered $status", status) }

    /** [url] did not arrive whole. */
    public fun failed(url: String, why: String): Unit = lock.withLock { lose(url, why, null) }

    private fun lose(url: String, why: String, status: Int?) {
        val (track, address) = (if (saving) find(url) else null) ?: return lose(url, why)
        when {
            track.isPastTheEnd(address) -> Unit

            status == null || !track.counted -> track.loss = track.loss ?: loss(url, why)

            track.lacks(address) <= MAX_SEGMENTS_PAST_THE_END -> Unit

            tracksEndApart && status in NOT_THERE -> if (track.end == null) {
                track.end = loss(url, why)
                tracks.values.forEach { it.wentOn = false }
            }

            else -> track.loss = track.loss ?: loss(url, why)
        }
        judge(track)
    }

    /** [url], which is a part of no track known here, did not arrive. */
    private fun lose(url: String, why: String) {
        if (saving) {
            firstLoss = firstLoss ?: loss(url, why)
        } else if (url in variants) {
            givenUp += url
        }
    }

    private fun judge(track: Track) {
        track.isSaved = track.isSaved || chosen
        if (track.isSaved || track.isRead) firstLoss = firstLoss ?: track.loss
    }

    /** The track that [url] is a part of, with the address the manifest has for it; null when there is none, or more than one. */
    private fun find(url: String): Pair<Track, String>? {
        val address = url.takeIf { known(it) } ?: redirects[url]?.takeIf { known(it) } ?: url
        listed[address]?.let { return it.track?.to(address) }
        val same = dash.values.filter { it.track(address) != null }
        val name = same.firstOrNull()?.track(address) ?: if (counted) trackByNumber(address) else return null
        // why: two representations may differ in nothing but the folder their manifest puts them in, which the template does not say
        val size = same.map { it.size }.distinct().singleOrNull()
        return tracks.getOrPut(name) { Track(size, counted = same.isEmpty() || same.any { it.counted }) } to address
    }

    private fun known(address: String) = address in listed || dash.values.any { it.track(address) != null }

    private fun loss(url: String, why: String): IOException {
        // why: the item keeps the message, and a path or a query may hold a token
        val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringAfterLast('@').removeSuffix(":443")
        return IOException("a part of the media did not arrive: $host $why")
    }

    /** The address without the segment number, the last one in its file name. The query stays, since it may be all that tells two tracks apart. */
    private fun trackByNumber(url: String): String {
        val path = url.substringBefore('?')
        val name = path.substringAfterLast('/')
        return path.removeSuffix(name) + LAST_NUMBER.replace(name.substringBeforeLast('.'), "") + url.removePrefix(path)
    }
}
