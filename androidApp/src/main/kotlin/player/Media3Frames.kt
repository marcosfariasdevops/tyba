package io.gitlab.marcosfariasdev.tyba.player

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

private const val PREVIEW_WIDTH = 256
private const val PREVIEW_HEIGHT = 256

/**
 * The seek bar's frames on Android (ADR 0132): MediaMetadataRetriever over the loaded progressive video stream, reading only the bytes
 * Media3's playback cache holds (or the local file), so it never asks the network. One retriever per stream, kept while the stream plays.
 * [io] must run one task at a time.
 */
@OptIn(UnstableApi::class)
internal class Media3Frames(private val context: Context, private val engine: Media3Engine, private val io: CoroutineDispatcher) : FrameGrabber<ImageBitmap> {
    private var retriever: MediaMetadataRetriever? = null
    private var openUrl: String? = null

    override suspend fun grab(millis: Long): ImageBitmap? = withContext(io) {
        val url = engine.previewUrl ?: return@withContext null
        val r = retrieverFor(url) ?: return@withContext null
        // why: the sync frame before the time decodes one picture, so a frame takes tens of milliseconds, not a GOP's worth of decoding
        runCatching { r.getScaledFrameAtTime(millis * 1000, MediaMetadataRetriever.OPTION_PREVIOUS_SYNC, PREVIEW_WIDTH, PREVIEW_HEIGHT) }.getOrNull()?.asImageBitmap()
    }

    private fun retrieverFor(url: String): MediaMetadataRetriever? {
        if (url == openUrl) retriever?.let { return it }
        retriever?.let { runCatching { it.release() } }
        retriever = null
        openUrl = null
        val r = MediaMetadataRetriever()
        // why: the stream's header may not be cached yet right after the load; the next grab tries again
        val opened = runCatching { if (isWebUrl(url)) r.setDataSource(CachedBytes(Media3Spans(engine.cache, url))) else r.setDataSource(context, url.toUri()) }.isSuccess
        if (!opened) {
            runCatching { r.release() }
            return null
        }
        retriever = r
        openUrl = url
        return r
    }
}

/** One stream's bytes in a cache: how many run on unbroken from a position, and a read of them. */
internal interface CachedSpans {
    /** Bytes cached from [position] on, at most [length]; zero or less when [position] is not cached. */
    fun cachedLength(position: Long, length: Long): Long

    /** Reads [length] cached bytes from [position] into [buffer] at [offset]; the count read. */
    fun read(position: Long, length: Int, buffer: ByteArray, offset: Int): Int

    /** The stream's length, or -1 when unknown. */
    val size: Long
}

/** [CachedSpans] of [key] in Media3's [cache]. */
@OptIn(UnstableApi::class)
private class Media3Spans(private val cache: Cache, private val key: String) : CachedSpans {
    private val uri = key.toUri()

    override val size: Long get() = ContentMetadata.getContentLength(cache.getContentMetadata(key))

    override fun cachedLength(position: Long, length: Long): Long = cache.getCachedLength(key, position, length)

    override fun read(position: Long, length: Int, buffer: ByteArray, offset: Int): Int {
        // why: no upstream, so a miss fails instead of reaching the network; a failed read throws on to the retriever, which ends the frame there
        val source = CacheDataSource(cache, null)
        try {
            source.open(DataSpec.Builder().setUri(uri).setKey(key).setPosition(position).setLength(length.toLong()).build())
            var read = 0
            while (read < length) {
                val n = source.read(buffer, offset + read, length - read)
                if (n == C.RESULT_END_OF_INPUT) break
                read += n
            }
            return read
        } finally {
            source.close()
        }
    }
}

/** What the retriever reads: only the bytes [spans] holds; a read of anything else ends the stream, as if the file stopped there. */
internal class CachedBytes(private val spans: CachedSpans) : MediaDataSource() {
    override fun getSize(): Long = spans.size

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        val cached = spans.cachedLength(position, size.toLong())
        if (cached <= 0) return -1
        val read = spans.read(position, cached.toInt(), buffer, offset)
        return if (read <= 0) -1 else read
    }

    override fun close() {}
}
