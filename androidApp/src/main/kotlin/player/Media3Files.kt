package io.gitlab.marcosfariasdev.tyba.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivingReader
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ServedFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val CHUNK = 64 * 1024

/** The [FileServer] of Media3, which reads the files inside the app through [ServedDataSource], so it opens no port. */
internal class Media3Files : FileServer {
    class Item(val file: ArrivingFile) {
        /** Ends when the file is no longer served, and what waits for its bytes with it. */
        val served: CompletableJob = SupervisorJob()
    }

    private val items = ConcurrentHashMap<String, Item>()

    override val origin: String get() = "tyba-file://served"

    override fun serve(file: ArrivingFile): ServedFile {
        val item = Item(file)
        val address = "$origin/${UUID.randomUUID()}"
        items[address] = item
        return object : ServedFile {
            override val url = address

            override fun close() {
                items.remove(address)
                item.served.cancel()
            }
        }
    }

    fun find(url: String): Item? = items[url]
}

/** Reads what [files] serves, and refuses every other address. */
@OptIn(UnstableApi::class)
internal class ServedDataSource(private val files: Media3Files) : BaseDataSource(false) {
    private var uri: Uri? = null
    private var item: Media3Files.Item? = null
    private var reader: ArrivingReader? = null
    private var position = 0L
    private var remaining = 0L
    private var started = false

    /** What was read and not given yet: Media3 often asks for a few bytes at a time. */
    private val chunk = ByteArray(CHUNK)
    private var given = 0
    private var held = 0

    override fun getUri(): Uri? = uri

    override fun open(dataSpec: DataSpec): Long {
        val found = files.find(dataSpec.uri.toString()) ?: throw IOException("not a file this app serves")
        val left = found.file.size - dataSpec.position
        if (left < 0) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        transferInitializing(dataSpec)
        item = found
        uri = dataSpec.uri
        position = dataSpec.position
        remaining = if (dataSpec.length == C.LENGTH_UNSET.toLong()) left else minOf(left, dataSpec.length)
        // why: kept inside, so a reader that came just as the wait was stopped is still closed
        if (remaining > 0) waiting(found) { reader = found.file.open(position until position + remaining) }
        started = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val from = reader
        val now = item
        if (remaining == 0L || from == null || now == null) return C.RESULT_END_OF_INPUT
        if (given == held) {
            given = 0
            held = 0
            held = waiting(now) { from.read(position, chunk) }.coerceAtLeast(0)
            if (held == 0) throw EOFException("the file ended before its size")
        }
        val read = minOf(length.toLong(), remaining, (held - given).toLong()).toInt()
        chunk.copyInto(buffer, offset, given, given + read)
        given += read
        position += read
        remaining -= read
        bytesTransferred(read)
        return read
    }

    // why: Media3 reads on a thread of its own and interrupts it to seek or stop, which runBlocking hears and a socket would not
    private fun <T> waiting(item: Media3Files.Item, block: suspend () -> T): T = try {
        runBlocking(item.served) { block() }
    } catch (e: InterruptedException) {
        throw InterruptedIOException().apply { initCause(e) }
    } catch (e: CancellationException) {
        throw IOException("the file is no longer served", e)
    }

    override fun close() {
        reader?.close()
        reader = null
        item = null
        uri = null
        given = 0
        held = 0
        if (started) transferEnded()
        started = false
    }
}
