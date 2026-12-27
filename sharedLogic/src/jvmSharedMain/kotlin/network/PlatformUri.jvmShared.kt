@file:JvmName("PlatformUriPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.io.File
import java.net.URI
import java.net.URISyntaxException

internal actual fun parseUri(input: String): ParsedUri? = try {
    URI(input).let { ParsedUri(it.scheme, it.userInfo, it.host, it.port, it.rawPath, it.rawQuery) }
} catch (_: URISyntaxException) {
    null
}

public actual fun fileUriPath(uri: String): String = File(URI(uri)).path
