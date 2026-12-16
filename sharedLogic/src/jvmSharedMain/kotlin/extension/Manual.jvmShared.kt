package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

internal actual fun inflateExtension(bytes: ByteArray): ByteArray = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readLimited() }

private fun InputStream.readLimited(): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = read(buf)
        if (n < 0) return out.toByteArray()
        out.write(buf, 0, n)
        if (out.size() > MAX_BYTES) throw ExtensionRejected("archive is larger than 16 MB")
    }
}

internal actual fun unzip(bytes: ByteArray): Map<String, ByteArray> = buildMap {
    var total = 0
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        while (true) {
            val e = zip.nextEntry ?: break
            if (e.isDirectory) continue
            val data = zip.readLimited()
            total += data.size
            if (total > MAX_BYTES) throw ExtensionRejected("archive is larger than 16 MB")
            put(e.name, data)
        }
    }
}
