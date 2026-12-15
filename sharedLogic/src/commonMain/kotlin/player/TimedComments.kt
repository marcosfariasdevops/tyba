package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.TimedComment
import io.gitlab.marcosfariasdev.tyba.extensionapi.TimedComments
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

public enum class CommentsMode { OFF, PANEL, OVERLAY }

public const val COMMENTS_SETTING: String = "player.comments"

/** Stored as the lowercase name; unset or unknown reads PANEL. Applies to time-synced comments and live chat alike. */
public val CommentsModePref: Pref<CommentsMode> =
    Pref(COMMENTS_SETTING, PrefScope.SYNCED, CommentsMode.PANEL, { it.name.lowercase() }) { v -> CommentsMode.entries.firstOrNull { it.name.lowercase() == v } }

/**
 * The comments of one video (an item or a part), loaded in the windows the extension returns.
 * Thread-confined: call from one coroutine (the UI's). [fetch] errors never escape: a failed window is retried after [retryMillis].
 */
public class TimedCommentsTrack(
    private val fetch: suspend (fromSeconds: Double) -> TimedComments,
    private val clock: () -> Long,
    private val prefetchSeconds: Double = 30.0,
    private val maxComments: Int = 20_000,
    private val retryMillis: Long = 10_000,
) {
    private class Window(var from: Double, var until: Double)

    // Sorted, non-overlapping, non-adjacent [from, until); until = +inf when the extension said "to the end".
    private val windows = ArrayList<Window>()
    private val byTime = ArrayList<TimedComment>() // sorted by (atSeconds, id)
    private val ids = HashSet<String>()
    private var retryAt = Long.MIN_VALUE

    public var failed: Boolean = false
        private set

    /** Loads the window that covers [positionSeconds] when missing (a seek outside the loaded range asks from that position), and the next one when within [prefetchSeconds] of the loaded end. */
    public suspend fun ensure(positionSeconds: Double) {
        if (failed && clock() < retryAt) return
        var w = windows.firstOrNull { positionSeconds >= it.from && positionSeconds < it.until }
        if (w == null) {
            if (!load(positionSeconds, positionSeconds)) return
            w = windows.firstOrNull { positionSeconds >= it.from && positionSeconds < it.until } ?: return
        }
        val end = w.until
        if (end.isFinite() && end - positionSeconds <= prefetchSeconds) load(end, positionSeconds)
    }

    private suspend fun load(from: Double, position: Double): Boolean {
        // why: user-triggered (a video playing); a source that cannot answer pauses the prefetch until the retry, whatever it throws
        val got = runCatchingExceptions { fetch(from) }.getOrElse {
            failed = true
            retryAt = clock() + retryMillis
            return false
        }
        failed = false
        // A window that does not advance would loop the prefetch: treat it as the end.
        val until = got.untilSeconds?.takeIf { it > from } ?: Double.POSITIVE_INFINITY
        addWindow(from, until)
        val fresh = got.comments.filter { it.atSeconds >= from && it.atSeconds < until && ids.add(it.id) }
        if (fresh.isNotEmpty()) {
            byTime.addAll(fresh)
            byTime.sortWith(ORDER) // TimSort: near-linear on the already sorted bulk
        }
        if (byTime.size > maxComments) evict(position)
        return true
    }

    private fun addWindow(from: Double, until: Double) {
        var f = from
        var u = until
        val it = windows.iterator()
        while (it.hasNext()) {
            val w = it.next()
            if (w.from <= u && f <= w.until) {
                f = minOf(f, w.from)
                u = maxOf(u, w.until)
                it.remove()
            }
        }
        val i = windows.indexOfFirst { it.from > f }.let { if (it < 0) windows.size else it }
        windows.add(i, Window(f, u))
    }

    private fun evict(position: Double) {
        fun dist(w: Window) = if (position < w.from) {
            w.from - position
        } else if (position >= w.until) {
            position - w.until
        } else {
            0.0
        }
        while (byTime.size > maxComments && windows.size > 1) {
            val far = windows.maxBy { dist(it) }
            windows.remove(far)
            byTime.removeAll { c -> (c.atSeconds >= far.from && c.atSeconds < far.until).also { if (it) ids.remove(c.id) } }
        }
    }

    private fun lowerBound(t: Double): Int {
        var lo = 0
        var hi = byTime.size
        while (lo < hi) {
            val m = (lo + hi) ushr 1
            if (byTime[m].atSeconds < t) lo = m + 1 else hi = m
        }
        return lo
    }

    /** Comments with atSeconds in [fromSeconds, toSeconds), by time then id. */
    public fun between(fromSeconds: Double, toSeconds: Double): List<TimedComment> {
        val out = ArrayList<TimedComment>()
        var i = lowerBound(fromSeconds)
        while (i < byTime.size && byTime[i].atSeconds < toSeconds) out.add(byTime[i++])
        return out
    }

    /** The last [max] comments at or before [positionSeconds] (the side panel's list). */
    public fun upTo(positionSeconds: Double, max: Int = 200): List<TimedComment> {
        var end = lowerBound(positionSeconds)
        while (end < byTime.size && byTime[end].atSeconds <= positionSeconds) end++
        return byTime.subList(maxOf(0, end - max), end).toList()
    }

    private companion object {
        val ORDER = compareBy<TimedComment>({ it.atSeconds }, { it.id })
    }
}
