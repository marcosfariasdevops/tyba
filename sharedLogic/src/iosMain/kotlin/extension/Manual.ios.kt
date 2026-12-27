package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.openZipBytes
import okio.Buffer
import okio.Path.Companion.toPath
import okio.use

private val root = "/".toPath()

internal actual fun unzip(bytes: ByteArray): Map<String, ByteArray> = buildMap {
    val zip = openZipBytes(bytes)
    var total = 0L
    for (path in zip.listRecursively(root)) {
        if (zip.metadata(path).isDirectory) continue
        val data = Buffer()
        zip.source(path).use { source ->
            while (source.read(data, 64L * 1024) >= 0) {
                if (total + data.size > MAX_BYTES) throw ExtensionRejected("archive is larger than 16 MB")
            }
        }
        total += data.size
        put(path.relativeTo(root).toString(), data.readByteArray())
    }
}
