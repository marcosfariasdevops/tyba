package io.gitlab.marcosfariasdev.tyba.sharedlogic.subtitle

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

public enum class SubtitleFormat(public val extension: String) { VTT("vtt"), SRT("srt"), ASS("ass"), TTML("ttml"), BCC("json") }

/** "vtt"/"webvtt", "srt"/"subrip", "ass"/"ssa", "ttml"/"dfxp"/"xml", "bcc"; case-insensitive; null for anything else. */
public fun subtitleFormatOf(name: String?): SubtitleFormat? = when (name?.trim()?.lowercase()) {
    "vtt", "webvtt" -> SubtitleFormat.VTT
    "srt", "subrip" -> SubtitleFormat.SRT
    "ass", "ssa" -> SubtitleFormat.ASS
    "ttml", "dfxp", "xml" -> SubtitleFormat.TTML
    "bcc" -> SubtitleFormat.BCC
    else -> null
}

private val suffixes = setOf("vtt", "srt", "ass", "ssa", "ttml", "dfxp")
private val fmtQuery = Regex("[?&](?:fmt|format)=([^&#]*)", RegexOption.IGNORE_CASE)

/** From the URL path's suffix (query ignored): .vtt .srt .ass .ssa .ttml .dfxp; also a `fmt=`/`format=` query value via subtitleFormatOf. Never .json/.xml (too vague). */
public fun subtitleFormatFromUrl(url: String): SubtitleFormat? {
    val path = url.substringBefore('#').substringBefore('?')
    val suffix = path.substringAfterLast('.', "").lowercase()
    if (suffix in suffixes) return subtitleFormatOf(suffix)
    return fmtQuery.find(url)?.let { subtitleFormatOf(it.groupValues[1]) }
}

private val srtBlock = Regex("""(?m)^\s*\d+\s*\r?\n\s*\d{1,2}:\d\d:\d\d[,.]\d{1,3}\s*-->""")

/** Sniffs the text (BOM and leading blank lines skipped): WEBVTT -> VTT; "[Script Info]" or "[Events]" -> ASS; an XML root `<tt` (optionally after `<?xml`) -> TTML; a JSON object with a "body" array of objects that have from/to/content -> BCC; a block "N\n00:00:01,000 --> ..." -> SRT; else null. */
public fun sniffSubtitle(text: String): SubtitleFormat? {
    val t = text.removePrefix("\uFEFF").trimStart()
    return when {
        t.startsWith("WEBVTT") -> SubtitleFormat.VTT
        t.startsWith("[Script Info]", true) || t.startsWith("[Events]", true) -> SubtitleFormat.ASS
        t.startsWith("<") && t.replace(Regex("""^<\?xml.*?\?>\s*""", RegexOption.DOT_MATCHES_ALL), "").startsWith("<tt") -> SubtitleFormat.TTML
        t.startsWith("{") && isBcc(t) -> SubtitleFormat.BCC
        srtBlock.containsMatchIn(t) -> SubtitleFormat.SRT
        else -> null
    }
}

private fun isBcc(t: String): Boolean {
    val body = (runCatching { Json.parseToJsonElement(t) }.getOrNull() as? JsonObject)?.get("body") as? JsonArray ?: return false
    return body.all { it is JsonObject && "from" in it && "to" in it && "content" in it }
}

/** declared (when known) > URL > sniff (when text given). */
public fun resolveSubtitleFormat(declared: String?, url: String, text: String?): SubtitleFormat? = subtitleFormatOf(declared) ?: subtitleFormatFromUrl(url) ?: text?.let(::sniffSubtitle)

/** Formats every engine reads; downloads keep these as they are (docs/player.md). */
public val STORED_AS_IS: Set<SubtitleFormat> = setOf(SubtitleFormat.VTT, SubtitleFormat.SRT, SubtitleFormat.ASS)
