package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.Writer

private const val TUNNEL_LOG_MAX_BYTES = 256L * 1024

// why: these lines name each host the app contacts, a browsing history the diagnostic log has no need for
private val LEFT_OUT = listOf("Resolving address for", "Health metric request")

/**
 * wireproxy's output in [file]: replaced when a run starts, unless the run is [continued] from the one before it, and started over when it
 * would pass [maxBytes], so the newest lines stay; without the lines that name the hosts the app contacts. wireproxy logs no key (only an
 * abbreviated peer public key). Never throws: a log that cannot be written stays empty.
 */
internal class WireproxyOutputLog(private val file: File?, private val maxBytes: Long = TUNNEL_LOG_MAX_BYTES, continued: Boolean = false) : Closeable {
    private var written = if (continued) file?.length() ?: 0L else 0L
    private var writer: Writer? = open(continued)

    private fun open(keep: Boolean): Writer? = file?.let { f ->
        runCatching {
            f.parentFile?.mkdirs()
            if (!keep) f.writeText("")
            // why: always at the end of the file, since the reader of the run before may still write its last line
            FileOutputStream(f, true).bufferedWriter()
        }.getOrNull()
    }

    @Synchronized
    fun line(text: String) {
        if (writer == null || LEFT_OUT.any { it in text }) return
        val size = text.toByteArray().size + 1L
        if (size > maxBytes) return
        if (written + size > maxBytes) {
            close()
            writer = open(keep = false)
            written = 0
        }
        val w = writer ?: return
        written += size
        val _ = runCatching {
            w.write(text)
            w.write("\n")
            w.flush()
        }
    }

    @Synchronized
    override fun close() {
        val _ = writer?.let { runCatching { it.close() } }
        writer = null
    }
}
