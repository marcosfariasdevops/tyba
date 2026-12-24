@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.plus
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.toLong
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import okio.Buffer
import platform.iconv.iconv
import platform.iconv.iconv_close
import platform.iconv.iconv_open
import platform.iconv.iconv_t
import platform.posix.E2BIG
import platform.posix.errno
import platform.posix.size_tVar

private const val OUT_BYTES = 8 * 1024

internal actual fun decodeCharset(bytes: ByteArray, offset: Int, length: Int, charset: String): String? {
    if (charset.equals("UTF-8", ignoreCase = true) || charset.equals("UTF8", ignoreCase = true)) return bytes.decodeToString(offset, offset + length)
    val converter = iconv_open("UTF-8", charset)
    // why: iconv_open answers (iconv_t)-1 for a charset it does not know
    if (converter.toLong() == -1L) return null
    return try {
        if (length == 0) "" else bytes.usePinned { convert(converter, it.addressOf(offset), length) }
    } finally {
        iconv_close(converter)
    }
}

private fun convert(converter: iconv_t?, start: CPointer<ByteVar>, length: Int): String = memScoped {
    val text = Buffer()
    val room = allocArray<ByteVar>(OUT_BYTES)
    val input = alloc<CPointerVar<ByteVar>>().apply { value = start }
    val left = alloc<size_tVar>().apply { value = length.convert() }
    while (left.value > 0u) {
        val output = alloc<CPointerVar<ByteVar>>().apply { value = room }
        val free = alloc<size_tVar>().apply { value = OUT_BYTES.convert() }
        val failed = iconv(converter, input.ptr, left.ptr, output.ptr, free.ptr).toLong() == -1L
        val reason = errno
        text.write(room.readBytes(OUT_BYTES - free.value.toInt()))
        // why: a byte the charset does not define becomes the replacement character, as the JDK's decoder writes it
        if (failed && reason != E2BIG) {
            text.writeUtf8("\uFFFD")
            input.value = input.value + 1
            left.value -= 1u
        }
    }
    text.readUtf8()
}
