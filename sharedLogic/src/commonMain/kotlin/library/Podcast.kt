package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.getCapped
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.SubtitleFormat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.sniffSubtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.toWebVtt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle.transcriptJsonToWebVtt
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

public data class TranscriptRef(val url: String, val type: String?)

/** One timed line of a transcript. */
public data class TranscriptCue(val startMillis: Long, val endMillis: Long, val text: String)

private const val TRANSCRIPT_SEP = '\t'

public fun encodeTranscripts(refs: List<TranscriptRef>): String? = refs.filter { '\n' !in it.url && TRANSCRIPT_SEP !in it.url }.joinToString("\n") { "${it.type.orEmpty().trim()}$TRANSCRIPT_SEP${it.url.trim()}" }.takeIf { it.isNotEmpty() }

public fun decodeTranscripts(s: String?): List<TranscriptRef> = s.orEmpty().lines().mapNotNull { l -> l.substringAfter(TRANSCRIPT_SEP, "").takeIf { it.isNotBlank() }?.let { TranscriptRef(it, l.substringBefore(TRANSCRIPT_SEP).ifBlank { null }) } }

private fun rank(type: String?): Int = when (type?.substringBefore(';')?.trim()?.lowercase()) {
    "text/vtt" -> 0
    "application/x-subrip", "application/srt" -> 1
    "application/json" -> 2
    "text/html" -> 3
    else -> 4
}

/** Entries best first: text/vtt, application/x-subrip, application/json, text/html, anything else (stable). */
public fun rankTranscripts(refs: List<TranscriptRef>): List<TranscriptRef> = refs.sortedBy { rank(it.type) }

/** Chapters from a Podcasting 2.0 chapters file, sorted by start; `toc: false` entries are left out. Empty when the text is not one. */
public fun parseChaptersJson(text: String): List<Chapter> {
    val list = ((runCatching { Json.parseToJsonElement(text.removePrefix(BOM)) }.getOrNull() as? JsonObject)?.get("chapters") as? JsonArray).orEmpty()
    return list.mapNotNull { c ->
        val o = c as? JsonObject ?: return@mapNotNull null
        if ((o["toc"] as? JsonPrimitive)?.booleanOrNull == false) return@mapNotNull null
        val start = (o["startTime"] as? JsonPrimitive)?.doubleOrNull?.takeIf { it >= 0 } ?: return@mapNotNull null
        val title = (o["title"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        Chapter(title, start, (o["img"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() })
    }.sortedBy { it.startSeconds }
}

private val vttTime = Regex("""(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{1,3})\s*-->\s*(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{1,3})""")
private val vttTag = Regex("<[^>]*>")

private fun ms(h: String, m: String, s: String, f: String): Long = ((h.ifEmpty { "0" }.toLong() * 60 + m.toLong()) * 60 + s.toLong()) * 1000 + f.padEnd(3, '0').toLong()

/** Cues of WebVTT [vtt], in order; markup removed. */
public fun parseVttCues(vtt: String): List<TranscriptCue> {
    val out = ArrayList<TranscriptCue>()
    var cur: Pair<Long, Long>? = null
    val buf = ArrayList<String>()
    fun flush() {
        cur?.let { (s, e) ->
            val t = buf.joinToString(" ").replace(vttTag, "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").trim()
            if (t.isNotEmpty()) out += TranscriptCue(s, e, t)
        }
        cur = null
        buf.clear()
    }
    for (line in vtt.removePrefix(BOM).lines()) {
        val m = vttTime.find(line)
        when {
            m != null -> {
                flush()
                val g = m.groupValues
                cur = ms(g[1], g[2], g[3], g[4]) to ms(g[5], g[6], g[7], g[8])
            }

            line.isBlank() -> flush()

            cur != null -> buf += line.trim()
        }
    }
    flush()
    return out
}

/** WebVTT for a transcript body: VTT as is, SRT and Podcasting 2.0 JSON converted; null for HTML and anything untimed. */
public fun transcriptToVtt(text: String, type: String?): String? = runCatching {
    when (type?.substringBefore(';')?.trim()?.lowercase()) {
        "text/vtt" -> text

        "application/x-subrip", "application/srt" -> toWebVtt(text, SubtitleFormat.SRT)

        "application/json" -> transcriptJsonToWebVtt(text)

        else -> when (sniffSubtitle(text)) {
            SubtitleFormat.VTT -> text
            SubtitleFormat.SRT -> toWebVtt(text, SubtitleFormat.SRT)
            else -> if (text.trimStart().startsWith("{")) transcriptJsonToWebVtt(text) else null
        }
    }
}.getOrNull()

/** The chapters and the timed transcript of one podcast item; each part is empty when the feed has none or the fetch failed. */
public data class PodcastExtras(val chapters: List<Chapter>, val transcriptVtt: String?) {
    val cues: List<TranscriptCue> get() = transcriptVtt?.let(::parseVttCues).orEmpty()
}

private const val EXTRAS_MAX_BYTES = 2L * 1024 * 1024

private suspend fun Library.fetchText(url: String): String? = try {
    http.getCapped(url, EXTRAS_MAX_BYTES)?.decodeToString()
} catch (e: CancellationException) {
    // why: a cancelled caller must stop, not get null extras back
    throw e
} catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
    null
}

/** Fetched through the shared client (so the proxy and DoH apply) when the item plays; a body over 2 MB counts as not fetched. The best transcript that fetches and is timed wins. */
public suspend fun Library.podcastExtras(source: String, itemId: String): PodcastExtras {
    val row = db.feed().get(source, itemId) ?: return PodcastExtras(emptyList(), null)
    val chapters = row.chaptersUrl?.let { fetchText(it) }?.let(::parseChaptersJson).orEmpty()
    var vtt: String? = null
    for (t in rankTranscripts(decodeTranscripts(row.transcripts))) {
        vtt = fetchText(t.url)?.let { transcriptToVtt(it, t.type) }
        if (vtt != null) break
    }
    return PodcastExtras(chapters, vtt)
}
