package io.gitlab.marcosfariasdev.tyba.player

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.os.SystemClock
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
import androidx.media3.exoplayer.hls.HlsManifest
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser
import io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics.Diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.isWebUrl
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

private const val PREVIEW_WIDTH = 256
private const val PREVIEW_HEIGHT = 256

/**
 * The seek bar's frames on Android, read only from the bytes Media3's playback cache holds (or the local file), so it never asks the
 * network. A progressive stream (docs/player.md): MediaMetadataRetriever over the stream, one retriever kept while the stream plays. An HLS or
 * DASH source (docs/player.md): the keyframe of the cached segment that holds the time, through [KeyframeDecoder]. [io] must run one task at a time.
 */
@OptIn(UnstableApi::class)
internal class Media3Frames(private val context: Context, private val engine: Media3Engine, private val io: CoroutineDispatcher) : FrameGrabber<ImageBitmap> {
    private var retriever: MediaMetadataRetriever? = null
    private var openUrl: String? = null
    private val keyframes = KeyframeDecoder(context, PREVIEW_WIDTH)
    private var lastSegment: SegmentBytes? = null
    private var lastFrame: ImageBitmap? = null
    private var variantsOf: HlsMultivariantPlaylist? = null
    private val variantPlaylists = mutableMapOf<String, HlsMediaPlaylist>()

    override suspend fun grab(millis: Long): ImageBitmap? = withContext(io) {
        when (val preview = engine.preview) {
            is PreviewSource.Stream -> streamFrame(preview.url, millis)
            is PreviewSource.Segments -> segmentFrame(preview, millis)
            null -> null
        }
    }

    private fun streamFrame(url: String, millis: Long): ImageBitmap? {
        val r = retrieverFor(url) ?: return null
        // why: the sync frame before the time decodes one picture, so a frame takes tens of milliseconds, not a GOP's worth of decoding
        return runCatching { r.getScaledFrameAtTime(millis * 1000, MediaMetadataRetriever.OPTION_PREVIOUS_SYNC, PREVIEW_WIDTH, PREVIEW_HEIGHT) }.getOrNull()?.asImageBitmap()
    }

    private fun segmentFrame(preview: PreviewSource.Segments, millis: Long): ImageBitmap? {
        val start = SystemClock.elapsedRealtime()
        val cache = Media3SegmentCache(engine.cache)
        val segment = cachedSegmentAt(preview.manifest, millis, preview.playing, cache, ::hlsPlaylists) ?: return null
        // why: the preview steps by a second and a segment lasts 2-10 s, so the same keyframe is asked for again
        if (segment == lastSegment) lastFrame?.let { return it }
        val parts = listOfNotNull(segment.init, segment.media).map { SpanPart(Media3Spans(engine.cache, it.key), it.position, it.length) }
        // why: a read the cache cannot serve ends the stream, and the extractor then finds no whole keyframe; the next grab tries again
        val frame = runCatching { keyframes.decode(CachedBytes(JoinedSpans(parts)), segment.seekUs) }.getOrNull() ?: return null
        Diagnostics.fact("seek bar frame", "${SystemClock.elapsedRealtime() - start} ms, ${frame.decoder}")
        return frame.bitmap.asImageBitmap().also {
            lastSegment = segment
            lastFrame = it
        }
    }

    /**
     * The media playlists of every variant playback loaded, the playing one first: Media3 keeps the first variant's playlist as the
     * manifest's for an ended stream even after an adaptive switch, and each variant's playlist went through the cache when it loaded.
     */
    private fun hlsPlaylists(manifest: HlsManifest): List<HlsMediaPlaylist> {
        val variants = manifest.multivariantPlaylist
        if (variants !== variantsOf) {
            variantsOf = variants
            variantPlaylists.clear()
        }
        val playing = (engine.preview as? PreviewSource.Segments)?.playing
        val loaded = variants.variants.sortedBy { it.format.id != playing }.mapNotNull { variant ->
            val url = variant.url.toString()
            if (url == manifest.mediaPlaylist.baseUri) manifest.mediaPlaylist else variantPlaylists[url] ?: cachedPlaylist(variants, url)?.also { variantPlaylists[url] = it }
        }
        return (loaded + manifest.mediaPlaylist).distinctBy { it.baseUri }
    }

    /** The media playlist at [url] when the cache holds all of it. */
    private fun cachedPlaylist(variants: HlsMultivariantPlaylist, url: String): HlsMediaPlaylist? {
        val spans = Media3Spans(engine.cache, url)
        val size = spans.size
        if (size <= 0 || size > Int.MAX_VALUE || spans.cachedLength(0, size) < size) return null
        val bytes = ByteArray(size.toInt())
        return runCatching {
            spans.read(0, bytes.size, bytes, 0)
            HlsPlaylistParser(variants, null).parse(url.toUri(), bytes.inputStream()) as? HlsMediaPlaylist
        }.getOrNull()
    }

    private fun retrieverFor(url: String): MediaMetadataRetriever? {
        if (url == openUrl) retriever?.let { return it }
        val _ = retriever?.let { runCatching { it.release() } }
        retriever = null
        openUrl = null
        val r = MediaMetadataRetriever()
        // why: the stream's header may not be cached yet right after the load; the next grab tries again
        val opened = runCatching { if (isWebUrl(url)) r.setDataSource(CachedBytes(Media3Spans(engine.cache, url))) else r.setDataSource(context, url.toUri()) }.isSuccess
        if (!opened) {
            val _ = runCatching { r.release() }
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

/** The playback cache as [cachedSegmentAt] reads it. */
@OptIn(UnstableApi::class)
private class Media3SegmentCache(private val cache: Cache) : SegmentCache {
    override fun cachedLength(key: String, position: Long, length: Long): Long = cache.getCachedLength(key, position, length)

    override fun contentLength(key: String): Long = ContentMetadata.getContentLength(cache.getContentMetadata(key))
}

/** [length] bytes of [spans] from [position], or all from [position] on when [length] is [C.LENGTH_UNSET]. */
internal class SpanPart(val spans: CachedSpans, val position: Long, val length: Long)

/** [parts] one after the other as one stream of unknown length: an HLS or DASH segment after its initialization. */
@OptIn(UnstableApi::class)
internal class JoinedSpans(private val parts: List<SpanPart>) : CachedSpans {
    override val size: Long get() = C.LENGTH_UNSET.toLong()

    override fun cachedLength(position: Long, length: Long): Long {
        val (part, offset, left) = locate(position) ?: return -length
        return part.spans.cachedLength(part.position + offset, minOf(length, left))
    }

    override fun read(position: Long, length: Int, buffer: ByteArray, offset: Int): Int {
        val (part, at, left) = locate(position) ?: return -1
        return part.spans.read(part.position + at, minOf(length.toLong(), left).toInt(), buffer, offset)
    }

    /** The part holding [position], the offset in it and the bytes it has from there. */
    private fun locate(position: Long): Triple<SpanPart, Long, Long>? {
        var start = 0L
        for (part in parts) {
            if (part.length == C.LENGTH_UNSET.toLong()) return Triple(part, position - start, Long.MAX_VALUE)
            if (position < start + part.length) return Triple(part, position - start, start + part.length - position)
            start += part.length
        }
        return null
    }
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
