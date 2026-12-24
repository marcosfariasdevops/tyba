package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

// why: Foundation's URL types follow RFC 3986 and repair what they do not like, while the allowlists and the proxy were written against java.net.URI,
// so this splits a URI the way that class does: RFC 2396, refusing instead of repairing, and no host for an authority that is not a server

private const val UNRESERVED_MARKS = "-_.!~*'()"
private const val PATH_MARKS = "$UNRESERVED_MARKS:@&=+$,;/"
private const val USER_INFO_MARKS = "$UNRESERVED_MARKS;:&=+$,"
private const val AUTHORITY_MARKS = "$UNRESERVED_MARKS$,;:@&=+"
private const val URI_MARKS = "$UNRESERVED_MARKS;/?:@&=+$,[]"
private val HOST_LABEL = Regex("[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?")

private fun Char.isAsciiAlnum() = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

private fun Char.isHexDigit() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

/** Whether [text] holds only letters, digits, [marks], well-formed escapes and visible characters outside ASCII. */
private fun legal(text: String, marks: String): Boolean = text.withIndex().all { (i, c) ->
    when {
        c == '%' -> i + 2 < text.length && text[i + 1].isHexDigit() && text[i + 2].isHexDigit()
        c.code < 0x80 -> c.isAsciiAlnum() || c in marks
        else -> !c.isISOControl() && !c.isWhitespace()
    }
}

/** The raw parts of a URI: an opaque one (`mailto:a@b`) has neither authority nor path. */
internal class UriParts(val scheme: String?, val authority: String?, val path: String?, val query: String?, val fragment: String?)

/** Splits [input] as `java.net.URI` does; null where that class throws. */
internal fun splitUri(input: String): UriParts? {
    val colon = input.indexOfFirst { it in ":/?#" }.takeIf { it >= 0 && input[it] == ':' }
    val scheme = colon?.let { input.substring(0, it) }
    if (scheme != null && (scheme.isEmpty() || scheme[0].let { !it.isAsciiAlnum() || it.isDigit() } || !scheme.all { it.isAsciiAlnum() || it in "+-." })) return null
    val rest = if (colon == null) input else input.substring(colon + 1)
    val fragment = rest.substringAfter('#', "").takeIf { '#' in rest }
    val body = rest.substringBefore('#')
    if (fragment != null && !legal(fragment, URI_MARKS)) return null
    if (scheme != null && !body.startsWith("/")) return if (body.isNotEmpty() && legal(body, URI_MARKS)) UriParts(scheme, null, null, null, fragment) else null
    val query = body.substringAfter('?', "").takeIf { '?' in body }
    val hierarchy = body.substringBefore('?')
    val authority = if (hierarchy.startsWith("//")) hierarchy.drop(2).substringBefore('/') else null
    val path = if (authority == null) hierarchy else hierarchy.drop(2 + authority.length)
    if (authority?.isEmpty() == true && path.isEmpty() && query == null && fragment == null) return null
    if (!legal(path, PATH_MARKS) || (query != null && !legal(query, URI_MARKS))) return null
    return UriParts(scheme, authority?.ifEmpty { null }, path, query, fragment)
}

private class Server(val userInfo: String?, val host: String, val port: Int)

/** [authority] as `[userinfo@]host[:port]`; null when it is not that. */
private fun serverOf(authority: String): Server? {
    val userInfo = authority.substringBefore('@', "").takeIf { '@' in authority }
    if (userInfo != null && !legal(userInfo, USER_INFO_MARKS)) return null
    val hostPort = authority.substringAfter('@')
    val host = if (hostPort.startsWith("[")) hostPort.substringBefore(']', "").ifEmpty { return null } + "]" else hostPort.substringBefore(':')
    val port = hostPort.removePrefix(host)
    if (port.isNotEmpty() && (port[0] != ':' || !port.drop(1).all { it in '0'..'9' })) return null
    if (!isHost(host)) return null
    return Server(userInfo, host, if (port.length < 2) -1 else port.drop(1).toIntOrNull() ?: return null)
}

private fun isHost(host: String): Boolean {
    if (host.startsWith("[")) return ':' in host && runCatching { resolveLiteral(host.removeSurrounding("[", "]")) }.isSuccess
    val numbers = host.split('.')
    if (numbers.size == 4 && numbers.all { n -> n.length in 1..3 && n.all { it in '0'..'9' } && n.toInt() <= 255 }) return true
    val labels = host.removeSuffix(".").split('.')
    return labels.all(HOST_LABEL::matches) && (labels.size == 1 || !labels.last()[0].isDigit())
}

/** [text] with its percent escapes read as UTF-8. */
private fun decodeEscapes(text: String): String {
    if ('%' !in text) return text
    val bytes = text.encodeToByteArray()
    val out = ByteArray(bytes.size)
    var size = 0
    var at = 0
    while (at < bytes.size) {
        if (bytes[at] == '%'.code.toByte()) {
            out[size++] = bytes.decodeToString(at + 1, at + 3).toInt(16).toByte()
            at += 3
        } else {
            out[size++] = bytes[at++]
        }
    }
    return out.decodeToString(0, size)
}

/** [path] as the path of a URI: what a path may not hold is escaped, and characters outside ASCII stay, as `File.toURI` writes them. */
internal fun encodeUriPath(path: String): String = buildString {
    for (c in path) {
        if (c.isAsciiAlnum() || c in PATH_MARKS || (c.code >= 0x80 && !c.isISOControl() && !c.isWhitespace())) {
            append(c)
        } else {
            for (b in c.toString().encodeToByteArray()) append('%').append((b.toInt() and 0xff).toString(16).uppercase().padStart(2, '0'))
        }
    }
}

/** Parses [input] as `java.net.URI` does, or more strictly; null where it is not a URI. */
internal fun parseStrictUri(input: String): ParsedUri? {
    val parts = splitUri(input) ?: return null
    val server = parts.authority?.let(::serverOf)
    if (server == null && parts.authority != null && !legal(parts.authority, AUTHORITY_MARKS)) return null
    return ParsedUri(parts.scheme, server?.userInfo?.let(::decodeEscapes), server?.host, server?.port ?: -1, parts.path, parts.query)
}

/** The path of a `file:` URI; see [fileUriPath]. */
internal fun strictFileUriPath(uri: String): String {
    val parts = requireNotNull(splitUri(uri)) { "not a URI" }
    require(parts.scheme.equals("file", ignoreCase = true) && !parts.path.isNullOrEmpty()) { "not a file: URI with a path" }
    require(parts.authority == null && parts.query == null && parts.fragment == null) { "a file: URI has only a path" }
    val path = decodeEscapes(parts.path)
    return if (path.length > 1) path.removeSuffix("/") else path
}

private const val HTTPS_PORT = 443

// why: stricter than OkHttp's parser, which the other platforms use and which repairs a URL (spaces, backslashes, dot segments, names outside ASCII): here such a
// URL is refused, and what is accepted reads the same
internal fun strictHttpsUrlOrNull(text: String): String? {
    val parts = splitUri(text.trim())?.takeIf { it.scheme.equals("https", ignoreCase = true) } ?: return null
    val server = parts.authority?.let(::serverOf) ?: return null
    if (server.port != -1 && server.port !in 1..65535) return null
    val path = parts.path?.ifEmpty { null } ?: "/"
    if (path.split('/').any { it.replace("%2e", ".", ignoreCase = true) in setOf(".", "..") }) return null
    val user = parts.authority.substringBefore('@', "").let { if (it.isEmpty()) "" else "$it@" }
    val port = if (server.port == -1 || server.port == HTTPS_PORT) "" else ":${server.port}"
    return "https://" + user + server.host.lowercase() + port + path + (parts.query?.let { "?$it" } ?: "") + (parts.fragment?.let { "#$it" } ?: "")
}
