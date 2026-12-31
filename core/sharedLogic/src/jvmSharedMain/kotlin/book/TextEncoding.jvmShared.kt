@file:JvmName("TextEncodingPlatform")

package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import java.nio.charset.Charset

internal actual fun decodeCharset(bytes: ByteArray, offset: Int, length: Int, charset: String): String? = runCatching { String(bytes, offset, length, Charset.forName(charset)) }.getOrNull()
