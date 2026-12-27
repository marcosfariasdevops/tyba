package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

private const val TLS_PORT = 443
private const val PLAYLIST = "#EXTM3U"
private const val BYTE_ORDER_MARK = "\u00EF\u00BB\u00BF"
private val SCHEME = Regex("""^[A-Za-z][A-Za-z0-9+.-]*:""")
private val TAG_ADDRESS = Regex("""([:,]\s*URI="?)((?:https:)?//[^\s",]+)""", RegexOption.IGNORE_CASE)

// why: only what FFmpeg opens from a DASH manifest, so a namespace or an address inside another one's query stays as it is
private val DASH_ADDRESS = Regex("""(<(?:\w+:)?BaseURL(?:\s[^<>]*)?>\s*(?:<!\[CDATA\[)?|\s(?:sourceURL|media|initialization|index)\s*=\s*["'])((?:https:)?//[^\s"'<>]+)""", RegexOption.IGNORE_CASE)

/**
 * [url] as mpv and FFmpeg get it. They open no TLS themselves, so an `https` address, or one that takes its scheme from the page it is on,
 * becomes an `http` one with its port written out, which [TlsBridge] reaches over TLS. Anything else comes back as it is.
 */
internal fun withoutTls(url: String): String {
    val rest = when {
        url.startsWith("https://", ignoreCase = true) -> url.drop("https://".length)
        url.startsWith("//") -> url.drop(2)
        else -> return url
    }
    val end = rest.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) rest.length else it }
    val authority = rest.take(end).removeSuffix(":")
    val hasPort = ':' in authority.substringAfterLast('@').substringAfterLast(']')
    return "http://$authority${if (hasPort) "" else ":$TLS_PORT"}${rest.drop(end)}"
}

/** The address [reference] names in what came from [base], as FFmpeg makes it: both and the result in the form of [withoutTls]; null when it names none. */
internal fun resolved(base: String, reference: String): String? {
    val plain = withoutTls(reference.substringBefore('#'))
    if (plain.isEmpty()) return null
    if (SCHEME.containsMatchIn(plain)) return plain.takeIf { it.startsWith("http://", ignoreCase = true) }
    val file = base.substringBefore('?')
    val root = file.indexOf('/', "http://".length).let { if (it < 0) file.length else it }
    val folder = file.substring(root).substringBeforeLast('/') + "/"
    val path = when {
        plain.startsWith("?") -> return file + plain
        plain.startsWith("/") -> plain
        else -> folder + plain
    }
    return file.take(root) + path.substringBefore('?').withoutDots() + path.substring(path.indexOf('?').let { if (it < 0) path.length else it })
}

/** This absolute path without its `.` and `..` segments. */
private fun String.withoutDots(): String {
    val kept = mutableListOf<String>()
    val segments = drop(1).split('/')
    for (segment in segments) {
        when (segment) {
            "." -> Unit
            ".." -> kept.removeLastOrNull()
            else -> kept += segment
        }
    }
    if (segments.last() in setOf(".", "..")) kept += ""
    return "/" + kept.joinToString("/")
}

/**
 * Whether a body that begins with [start] (its bytes as characters) is an HLS playlist or a DASH manifest. A media segment never is: an
 * encrypted one can begin with any byte, so the first character alone says nothing.
 */
internal fun isManifest(start: String): Boolean {
    val text = start.removePrefix(BYTE_ORDER_MARK)
    return text.startsWith(PLAYLIST) || (text.trimStart().startsWith("<") && "<MPD" in text)
}

/** The HLS playlist or DASH manifest [text] with each address FFmpeg opens from it [withoutTls]; one it does not find stays `https`, which FFmpeg may not open. */
internal fun manifestWithoutTls(text: String): String = if (text.removePrefix(BYTE_ORDER_MARK).startsWith(PLAYLIST)) {
    text.split('\n').joinToString("\n") { line ->
        when {
            !line.startsWith("#") -> withoutTls(line)
            line.startsWith("#EXT-X-") -> TAG_ADDRESS.eachWithoutTls(line)
            else -> line
        }
    }
} else {
    DASH_ADDRESS.eachWithoutTls(text)
}

private fun Regex.eachWithoutTls(text: String) = replace(text) { it.groupValues[1] + withoutTls(it.groupValues[2]) }
