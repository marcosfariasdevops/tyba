package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

/** [length] bytes of [bytes] from [offset] decoded as the charset named [charset], or null when the platform has no such charset. Malformed input is replaced. */
internal expect fun decodeCharset(bytes: ByteArray, offset: Int, length: Int, charset: String): String?
