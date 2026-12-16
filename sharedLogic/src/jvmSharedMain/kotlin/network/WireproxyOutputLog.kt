package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.io.Closeable
import java.io.File
import java.io.Writer

private const val TUNNEL_LOG_MAX_BYTES = 256L * 1024

// why: these lines name each host the app contacts, a browsing history the diagnostic log has no need for
private val LEFT_OUT = listOf("Resolving address for", "Health metric request")

/**
 * wireproxy's output for one run in [file]: replaced when the run starts, and started over when it would pass [maxBytes], so the newest
 * lines stay; without the lines that name the hosts the app contacts. wireproxy logs no key (only an abbreviated peer public key). Never
 * throws: a log that cannot be written stays empty.
 */
internal class WireproxyOutputLog(private val file: File?, private val maxBytes: Long = TUNNEL_LOG_MAX_BYTES) : Closeable {
    private var writer: Writer? = open()
    private var written = 0L

    private fun open(): Writer? = file?.let { f ->
        runCatching {
            f.parentFile?.mkdirs()
            f.bufferedWriter()
        }.getOrNull()
    }

    @Synchronized
    fun line(text: String) {
        if (writer == null || LEFT_OUT.any { it in text }) return
        val size = text.toByteArray().size + 1L
        if (size > maxBytes) return
        if (written + size > maxBytes) {
            close()
            writer = open()
            written = 0
        }
        val w = writer ?: return
        written += size
        runCatching {
            w.write(text)
            w.write("\n")
            w.flush()
        }
    }

    @Synchronized
    override fun close() {
        writer?.let { runCatching { it.close() } }
        writer = null
    }
}
