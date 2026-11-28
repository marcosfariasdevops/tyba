package io.gitlab.marcosfariasdev.tyba.download

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.storage.StorageManager
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.muxer.MediaMuxerCompat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestFetcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

/** Android [DownloadHost]: app-specific external volumes, unmetered check, Media3 MP4 muxer. Pass the application context. */
class AndroidDownloadHost(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : DownloadHost {
    override fun locations(): List<DownloadLocation> {
        val sm = context.getSystemService(StorageManager::class.java)
        val list = context.getExternalFilesDirs(null).filterNotNull().map { File(it, "downloads") }
            .map { DownloadLocation(it.absolutePath, sm.getStorageVolume(it)?.getDescription(context)) }
        return list.ifEmpty { listOf(DownloadLocation(File(context.filesDir, "downloads").absolutePath)) }
    }

    override fun unmetered(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    }

    override val muxExtension = "mp4"
    override val manifests: ManifestFetcher? = null

    @OptIn(UnstableApi::class)
    override suspend fun mux(video: File, audio: File, out: File) = withContext(ioDispatcher) {
        val ex = arrayOf(MediaExtractor(), MediaExtractor())
        var muxer: MediaMuxerCompat? = null
        try {
            ex[0].setDataSource(video.path)
            ex[1].setDataSource(audio.path)
            val formats = arrayOfNulls<MediaFormat>(2)
            for ((i, prefix) in listOf("video/", "audio/").withIndex()) {
                val e = ex[i]
                val t = (0 until e.trackCount).firstOrNull { e.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true }
                    ?: throw IOException("no ${prefix.dropLast(1)} track")
                e.selectTrack(t)
                formats[i] = e.getTrackFormat(t)
            }
            muxer = MediaMuxerCompat(out.path, MediaMuxerCompat.OUTPUT_FORMAT_MP4)
            val tracks = IntArray(2) { muxer.addTrack(checkNotNull(formats[it]) { "track format missing" }) }
            muxer.start()
            // getSampleSize needs API 28 (minSdk 26): start from the tracks' declared max sample size.
            val declared = formats.filterNotNull().maxOf { f -> if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0 }
            var buf = ByteBuffer.allocateDirect(maxOf(1 shl 20, declared))
            val info = MediaCodec.BufferInfo()
            val ended = BooleanArray(2)
            while (!ended[0] || !ended[1]) {
                coroutineContext.ensureActive()
                val i = when {
                    ended[0] -> 1
                    ended[1] -> 0
                    ex[0].sampleTime <= ex[1].sampleTime -> 0
                    else -> 1
                }
                val e = ex[i]
                if (Build.VERSION.SDK_INT >= 28) {
                    val need = e.sampleSize.toInt()
                    if (need > buf.capacity()) buf = ByteBuffer.allocateDirect(need)
                }
                val size = e.readSampleData(buf, 0)
                if (size < 0) {
                    ended[i] = true
                    continue
                }
                val key = if (e.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                info.set(0, size, e.sampleTime, key)
                muxer.writeSampleData(tracks[i], buf, info)
                e.advance()
            }
            muxer.stop()
        } catch (@Suppress("TooGenericExceptionCaught") t: Throwable) {
            // why: cleans up, then rethrows the same exception
            out.delete()
            throw t
        } finally {
            runCatching { muxer?.release() }
            ex.forEach { it.release() }
        }
    }
}
