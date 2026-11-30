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
        val opened = runCatching { if (isWebUrl(url)) r.setDataSource(CachedBytes(engine.cache, url)) else r.setDataSource(context, url.toUri()) }.isSuccess
        if (!opened) {
            runCatching { r.release() }
            return null
        }
        retriever = r
        openUrl = url
        return r
    }
}

/** The bytes of [key] that [cache] holds; a read of anything else ends the stream, as if the file stopped there. */
@OptIn(UnstableApi::class)
private class CachedBytes(private val cache: Cache, private val key: String) : MediaDataSource() {
    private val uri = key.toUri()

    override fun getSize(): Long = ContentMetadata.getContentLength(cache.getContentMetadata(key))

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        val cached = cache.getCachedLength(key, position, size.toLong())
        if (cached <= 0) return -1
        // why: no upstream, so a miss fails instead of reaching the network
        val source = CacheDataSource(cache, null)
        // why: a failed read throws on to the retriever, which ends the frame there
        try {
            source.open(DataSpec.Builder().setUri(uri).setKey(key).setPosition(position).setLength(cached).build())
            var read = 0
            while (read < cached) {
                val n = source.read(buffer, offset + read, (cached - read).toInt())
                if (n == C.RESULT_END_OF_INPUT) break
                read += n
            }
            return if (read == 0) -1 else read
        } finally {
            source.close()
        }
    }

    override fun close() {}
}
