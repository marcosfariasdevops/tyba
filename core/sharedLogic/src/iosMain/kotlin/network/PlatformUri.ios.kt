package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

internal actual fun parseUri(input: String): ParsedUri? = parseStrictUri(input)

public actual fun fileUriPath(uri: String): String = strictFileUriPath(uri)

internal actual fun httpsUrlOrNull(text: String): String? = strictHttpsUrlOrNull(text)
