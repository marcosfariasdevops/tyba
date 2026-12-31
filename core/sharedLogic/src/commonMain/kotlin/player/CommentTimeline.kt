package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment

// why: CJK text often runs straight into a link with no space, so a URL stops at the first wide character
/** A web link in free text: `http(s)://` or a bare `www.`, before trailing punctuation is trimmed. */
public val URL_PATTERN: Regex = Regex("""(?<![\w./@-])(?:https?://|www\.)[^\s<>"　-￿]+""", RegexOption.IGNORE_CASE)
private val timePattern = Regex("""(?<![\w:./])(?:(\d{1,2}):([0-5]\d)|(\d{1,3})):([0-5]\d)(?![\w:])""")

/** A `m:ss` or `h:mm:ss` in text: where it sits ([start] until [end]) and the [seconds] it names. */
public data class Timestamp(val start: Int, val end: Int, val seconds: Long)

/** The timestamps of [text], not those inside a web link, in order. The one definition of a timestamp: links in text and comment timelines share it. */
public fun timestampsIn(text: String): List<Timestamp> {
    val urls = URL_PATTERN.findAll(text).map { it.range }.toList()
    return timePattern.findAll(text).filter { m -> urls.none { m.range.first <= it.last && m.range.last >= it.first } }.map { m ->
        val (h, hm, m1, s) = m.destructured
        val seconds = if (h.isNotEmpty()) h.toLong() * 3600 + hm.toLong() * 60 + s.toLong() else m1.toLong() * 60 + s.toLong()
        Timestamp(m.range.first, m.range.last + 1, seconds)
    }.toList()
}

/** The distinct times, in seconds, that [text] names, in the order they appear. */
public fun commentTimes(text: String): List<Long> = timestampsIn(text).map { it.seconds }.distinct()

private const val SEPARATORS = "-–—:|•·()[]>"

/**
 * The chapters a comment lists: 3 or more lines that each hold a timestamp, sorted by time, one per time.
 * A title is its line without the timestamp and the separators around it, blank when nothing else is there (the UI numbers those). Null below 3.
 */
public fun chaptersInComment(text: String): List<Chapter>? {
    val rows = text.lines().mapNotNull { line ->
        val t = timestampsIn(line).firstOrNull() ?: return@mapNotNull null
        val title = (line.substring(0, t.start) + " " + line.substring(t.end)).trim { it.isWhitespace() || it in SEPARATORS }
        t.seconds to title
    }.distinctBy { it.first }.sortedBy { it.first }
    if (rows.size < 3) return null
    return rows.map { (s, title) -> Chapter(title, s.toDouble()) }
}

/** The times a comment points at the video with: one or two. Three or more make it a chapter list, which marks no moment. */
private fun momentTimes(c: Comment): List<Long> = commentTimes(c.text).takeIf { it.size in 1..2 }.orEmpty()

/** The comments that name a time near [ms]: the most named time of a slot of the video, and the slot's comments, most liked first. */
public class CommentMoment(public val ms: Long, public val comments: List<Comment>)

/**
 * The moments of the video that comments point at, in time order: comments naming 1 or 2 times, grouped into [slots] slots of the video;
 * a slot sits at its most named time (the earlier one on a tie) and lists its comments by likes. A moment less than a slot after the one before it
 * joins it, so that no two are closer than a slot. Times past [durationMillis] are left out.
 */
public fun commentMoments(comments: List<Comment>, durationMillis: Long, slots: Int): List<CommentMoment> {
    if (durationMillis <= 0 || slots <= 0) return emptyList()
    val hits = comments.flatMap { c -> momentTimes(c).map { it * 1000 }.filter { it < durationMillis }.map { it to c } }
    val size = (durationMillis / slots).coerceAtLeast(1000)
    val moments = hits.groupBy { it.first / size }.map { (_, group) ->
        val at = group.groupingBy { it.first }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<Long, Int>> { it.value }.thenBy { it.key }).first().key
        CommentMoment(at, group.map { it.second })
    }.sortedBy { it.ms }
    val apart = mutableListOf<CommentMoment>()
    moments.forEach { m ->
        val last = apart.lastOrNull()
        if (last != null && m.ms - last.ms < size) apart[apart.lastIndex] = CommentMoment(last.ms, last.comments + m.comments) else apart += m
    }
    return apart.map { m -> CommentMoment(m.ms, m.comments.distinctBy { it.id }.sortedByDescending { it.likes ?: 0 }) }
}

/** A comment's chapters standing in for an item's, for this playback only: whose they are and the list. */
public data class CommentChapters(val commentId: String, val author: String, val chapters: List<Chapter>)
