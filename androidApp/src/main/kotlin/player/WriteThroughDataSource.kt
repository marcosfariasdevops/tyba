package io.gitlab.marcosfariasdev.tyba.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory

/**
 * Playback's reads of an HLS or DASH source (docs/player.md): a request whose first byte the [cache] lacks is downloaded through it, so the seek
 * bar can decode the segment later, and a request the cache already starts goes to the network as it did before the cache, so a playlist
 * or manifest is never served stale from an earlier play.
 */
@OptIn(UnstableApi::class)
internal class WriteThroughDataSource(private val cache: Cache, private val upstream: DataSource.Factory) : DataSource.Factory {
    private val through = CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(upstream).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    override fun createDataSource(): DataSource = Routed(cache, upstream.createDataSource(), through.createDataSource())

    private class Routed(private val cache: Cache, private val direct: DataSource, private val through: DataSource) : DataSource {
        private var current: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            direct.addTransferListener(transferListener)
            through.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val key = CacheKeyFactory.DEFAULT.buildCacheKey(dataSpec)
            val source = if (cache.getCachedLength(key, dataSpec.position, 1) > 0) direct else through
            current = source
            return source.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = checkNotNull(current).read(buffer, offset, length)

        override fun getUri(): Uri? = current?.uri

        override fun getResponseHeaders(): Map<String, List<String>> = current?.responseHeaders ?: emptyMap()

        override fun close() {
            val source = current
            current = null
            source?.close()
        }
    }
}
