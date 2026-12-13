package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

/** The parts of a URI the app reads, as `java.net.URI` splits them; make one with [parseUri]. */
internal class ParsedUri(val scheme: String?, val userInfo: String?, val host: String?, val port: Int, val rawPath: String?, val rawQuery: String? = null)

/** Parses [input] as an RFC 2396 URI, or returns null where it is not one. [ParsedUri.port] is -1 when there is none. */
internal expect fun parseUri(input: String): ParsedUri?

/** The file path a `file:` URI names. Throws [IllegalArgumentException] where [uri] is not an absolute hierarchical `file:` URI, and `java.net.URISyntaxException` where it is malformed. */
public expect fun fileUriPath(uri: String): String
