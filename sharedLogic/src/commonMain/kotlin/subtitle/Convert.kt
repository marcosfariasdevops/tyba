package io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.Node
import com.fleeksoft.ksoup.nodes.TextNode
import com.fleeksoft.ksoup.parser.Parser
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.roundToLong

public class SubtitleConversionFailed(message: String) : Exception(message)

private class Cue(val start: Long, val end: Long, val text: String)

/** WebVTT for [text] in [format]; VTT is returned unchanged. Throws SubtitleConversionFailed when nothing parses. */
public fun toWebVtt(text: String, format: SubtitleFormat): String {
    if (format == SubtitleFormat.VTT) return text
    val src = text.removePrefix("\uFEFF")
    val cues = when (format) {
        SubtitleFormat.SRT -> srt(src)
        SubtitleFormat.ASS -> ass(src)
        SubtitleFormat.TTML -> ttml(src)
        else -> bcc(src)
    }.filter { it.text.isNotBlank() }.sortedBy { it.start }
    if (cues.isEmpty()) throw SubtitleConversionFailed("no cues in ${format.name} subtitle")
    return buildString {
        append("WEBVTT\n\n")
        for (c in cues) {
            val end = if (c.end > c.start) c.end else c.start + 1
            append(stamp(c.start)).append(" --> ").append(stamp(end)).append('\n')
            append(c.text.trim().replace(Regex("\n\\s*\n+"), "\n")).append("\n\n")
        }
    }
}

public data class EngineSubtitle(val text: String, val format: SubtitleFormat)

/** [text] as is when its resolved format is in [readable], else converted to VTT. A format that does not resolve throws SubtitleConversionFailed (callers then pass the original track through). */
public fun forEngine(text: String, declared: String?, url: String, readable: Set<SubtitleFormat>): EngineSubtitle {
    val f = resolveSubtitleFormat(declared, url, text) ?: throw SubtitleConversionFailed("unknown subtitle format")
    return if (f in readable) EngineSubtitle(text, f) else EngineSubtitle(toWebVtt(text, f), SubtitleFormat.VTT)
}

private fun stamp(ms: Long): String {
    fun p(v: Long, n: Int) = v.toString().padStart(n, '0')
    return "${p(ms / 3_600_000, 2)}:${p(ms / 60_000 % 60, 2)}:${p(ms / 1000 % 60, 2)}.${p(ms % 1000, 3)}"
}

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

// why: more hour digits than this overflow a Long, and such a time is not one a file means
private val clock = Regex("""^(\d{1,9}):(\d{1,2}):(\d{1,2})(?:[.,](\d+))?$""")

/** H:MM:SS with an optional fraction of a second (ms in SRT/VTT, cs in ASS: both read as a decimal fraction). */
private fun clockMs(s: String): Long? {
    val m = clock.find(s.trim()) ?: return null
    val (h, mi, se, fr) = m.destructured
    val ms = fr.take(3).padEnd(3, '0').toLong()
    return ((h.toLong() * 60 + mi.toLong()) * 60 + se.toLong()) * 1000 + ms
}

// SRT

private val srtTime = Regex("""(\d+:\d{1,2}:\d{1,2}[,.]\d+)\s*-->\s*(\d+:\d{1,2}:\d{1,2}[,.]\d+)""")
private val braceTag = Regex("""\{[^}]*}""")

private fun srt(t: String): List<Cue> {
    val out = ArrayList<Cue>()
    var cur: Pair<Long, Long>? = null
    val buf = ArrayList<String>()
    fun flush() {
        cur?.let { (s, e) -> out += Cue(s, e, srtText(buf.joinToString("\n"))) }
        cur = null
        buf.clear()
    }
    val lines = t.lines()
    for ((i, line) in lines.withIndex()) {
        val m = srtTime.find(line)
        when {
            // why: a cue not followed by a blank line is followed by the next cue's index, which is not text
            cur != null && m == null && line.isNotBlank() && line.trim().all { it.isDigit() } && lines.getOrNull(i + 1)?.let { srtTime.containsMatchIn(it) } == true -> flush()

            m != null -> {
                flush()
                val s = clockMs(m.groupValues[1])
                val e = clockMs(m.groupValues[2])
                if (s != null && e != null) cur = s to e
            }

            line.isBlank() -> flush()

            cur != null -> buf += line.trim()
        }
    }
    flush()
    return out
}

private fun srtText(s: String) = esc(s.replace(braceTag, "")).replace(Regex("&lt;(/?[ibu])&gt;", RegexOption.IGNORE_CASE), "<$1>")

// ASS/SSA

private val assDefault = "layer,start,end,style,name,marginl,marginr,marginv,effect,text".split(',')

private fun ass(t: String): List<Cue> {
    var inEvents = false
    var fields = assDefault
    val out = ArrayList<Cue>()
    for (raw in t.lines()) {
        val line = raw.trim()
        if (line.startsWith("[")) {
            inEvents = line.equals("[Events]", true)
            continue
        }
        if (!inEvents) continue
        when {
            line.startsWith("Format:", true) -> fields = line.substringAfter(':').split(',').map { it.trim().lowercase() }

            line.startsWith("Dialogue:", true) -> {
                val p = line.substringAfter(':').trimStart().split(',', limit = fields.size)
                val si = fields.indexOf("start")
                val ei = fields.indexOf("end")
                val ti = fields.indexOf("text")
                if (p.size < fields.size || si < 0 || ei < 0 || ti < 0) continue
                val s = clockMs(p[si]) ?: continue
                val e = clockMs(p[ei]) ?: continue
                val txt = p[ti].replace(braceTag, "").replace(Regex("""\\[Nn]"""), "\n").replace("\\h", " ")
                out += Cue(s, e, esc(txt))
            }
        }
    }
    return out
}

// TTML

private val offset = Regex("""^(\d+(?:\.\d+)?)(ms|h|m|s|f|t)$""")

private fun ttmlTime(s: String, frameRate: Double, tickRate: Double): Long? {
    val v = s.trim()
    clockMs(v)?.let { return it }
    val fr = Regex("""^(\d{1,9}):(\d{1,2}):(\d{1,2}):(\d+)$""").find(v)
    if (fr != null) {
        val (h, m, se, f) = fr.destructured
        return ((h.toLong() * 60 + m.toLong()) * 60 + se.toLong()) * 1000 + (f.toDouble() / frameRate * 1000).roundToLong()
    }
    val o = offset.find(v) ?: return null
    val n = o.groupValues[1].toDouble()
    val ms = when (o.groupValues[2]) {
        "h" -> n * 3_600_000
        "m" -> n * 60_000
        "s" -> n * 1000
        "ms" -> n
        "f" -> n / frameRate * 1000
        else -> n / tickRate * 1000
    }
    return ms.roundToLong()
}

// why: a nested document must not overflow the stack; text deeper than this is dropped
private const val TTML_MAX_DEPTH = 64

private fun ttmlText(n: Node, sb: StringBuilder, depth: Int = 0) {
    when {
        depth > TTML_MAX_DEPTH -> Unit
        n is TextNode -> sb.append(n.text().replace(Regex("\\s+"), " "))
        n is Element && n.tagName().substringAfter(':').equals("br", true) -> sb.append('\n')
        else -> n.childNodes().forEach { ttmlText(it, sb, depth + 1) }
    }
}

// shortcut: `begin` on an ancestor div/body is ignored, only the p's own times count; upgrade when a real file nests timing.
private fun ttml(t: String): List<Cue> {
    val doc = Ksoup.parse(t, parser = Parser.xmlParser())
    val root = doc.children().firstOrNull()
    val frameRate = root?.attr("ttp:frameRate")?.toDoubleOrNull()?.takeIf { it > 0 } ?: 30.0
    val tickRate = root?.attr("ttp:tickRate")?.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
    // why: a prefixed document (<tt:p>) is not matched by the "p" selector
    return doc.getAllElements().filter { it.tagName().substringAfter(':').equals("p", true) }.mapNotNull { p ->
        val b = p.attr("begin").takeIf { it.isNotBlank() }?.let { ttmlTime(it, frameRate, tickRate) } ?: return@mapNotNull null
        val e = p.attr("end").takeIf { it.isNotBlank() }?.let { ttmlTime(it, frameRate, tickRate) }
            ?: p.attr("dur").takeIf { it.isNotBlank() }?.let { ttmlTime(it, frameRate, tickRate) }?.plus(b)
            ?: return@mapNotNull null
        val sb = StringBuilder()
        p.childNodes().forEach { ttmlText(it, sb) }
        Cue(b, e, esc(sb.lines().joinToString("\n") { it.trim() }))
    }
}

// Bilibili BCC

private fun bcc(t: String): List<Cue> {
    val body = (runCatching { Json.parseToJsonElement(t) }.getOrNull() as? JsonObject)?.get("body") as? JsonArray ?: return emptyList()
    return body.mapNotNull { c ->
        val o = c as? JsonObject ?: return@mapNotNull null
        val s = (o["from"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
        val e = (o["to"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
        val txt = (o["content"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
        Cue((s * 1000).roundToLong(), (e * 1000).roundToLong(), esc(txt))
    }
}

/** WebVTT with [cues], which are plain text. */
internal fun cuesToWebVtt(cues: List<TranscriptCue>): String = buildString {
    append("WEBVTT\n\n")
    for (c in cues) append(stamp(c.startMillis)).append(" --> ").append(stamp(c.endMillis.coerceAtLeast(c.startMillis + 1))).append('\n').append(esc(c.text)).append("\n\n")
}

/** WebVTT for a Podcasting 2.0 JSON transcript (`segments` of startTime, endTime, body, speaker); a missing endTime runs to the next start. Throws SubtitleConversionFailed when nothing parses. */
public fun transcriptJsonToWebVtt(text: String): String {
    val segments = ((runCatching { Json.parseToJsonElement(text.removePrefix("\uFEFF")) }.getOrNull() as? JsonObject)?.get("segments") as? JsonArray).orEmpty()
    val raw = segments.mapNotNull { c ->
        val o = c as? JsonObject ?: return@mapNotNull null
        val s = (o["startTime"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
        val body = (o["body"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val speaker = (o["speaker"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        Triple((s * 1000).roundToLong(), (o["endTime"] as? JsonPrimitive)?.doubleOrNull?.let { (it * 1000).roundToLong() }, (speaker?.let { "$it: " }.orEmpty()) + body)
    }.sortedBy { it.first }
    val cues = raw.mapIndexed { i, (s, e, t) -> Cue(s, e ?: raw.getOrNull(i + 1)?.first ?: (s + 5000), esc(t)) }
    if (cues.isEmpty()) throw SubtitleConversionFailed("no cues in JSON transcript")
    return buildString {
        append("WEBVTT\n\n")
        for (c in cues) {
            val end = if (c.end > c.start) c.end else c.start + 1
            append(stamp(c.start)).append(" --> ").append(stamp(end)).append('\n').append(c.text.trim()).append("\n\n")
        }
    }
}
