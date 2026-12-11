package io.gitlab.marcosfariasdev.tyba.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.MediaExtractorCompat
import java.nio.ByteBuffer

private const val DEQUEUE_US = 10_000L
private const val DECODE_TIMEOUT_MS = 1_000L
private const val SD_HEIGHT = 576

/** One decoded picture and the decoder that made it. */
internal class Keyframe(val bitmap: Bitmap, val decoder: String)

/**
 * Decodes one keyframe of an HLS or DASH segment (docs/player.md): Media3's extractors (MediaExtractorCompat, the ones playback parses the same
 * bytes with) find the first keyframe in [bytes], or the one at or before `seekUs` in a whole file, and a MediaCodec decoder turns it into a
 * picture [width] px wide. A software decoder comes first, so the preview never takes a hardware decoder from playback.
 */
@OptIn(UnstableApi::class)
internal class KeyframeDecoder(private val context: Context, private val width: Int) {
    private val decoders = mutableMapOf<String, List<String>>()

    /** The keyframe, or null when [bytes] ends before one is whole (the cache has no more) or no decoder takes it. */
    fun decode(bytes: MediaDataSource, seekUs: Long?): Keyframe? {
        val extractor = MediaExtractorCompat(context)
        try {
            extractor.setDataSource(bytes)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") } ?: return null
            extractor.selectTrack(track)
            if (seekUs != null) extractor.seekTo(seekUs, MediaExtractorCompat.SEEK_TO_PREVIOUS_SYNC)
            while (extractor.sampleTrackIndex == track && (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) == 0) extractor.advance()
            if (extractor.sampleTrackIndex != track) return null
            val bytesOfSample = ByteArray(extractor.sampleSize.toInt())
            val size = extractor.readSampleData(ByteBuffer.wrap(bytesOfSample), 0)
            if (size <= 0) return null
            val format = extractor.getTrackFormat(track)
            val rotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0
            return decode(format, ByteBuffer.wrap(bytesOfSample, 0, size), extractor.sampleTime)?.let { rotated(it, rotation) }
        } finally {
            extractor.release()
        }
    }

    private fun decode(format: MediaFormat, sample: ByteBuffer, timeUs: Long): Keyframe? {
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, maxOf(sample.limit(), if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0))
        for (name in decoders.getOrPut(mime) { decodersFor(mime) }) {
            val codec = runCatching { MediaCodec.createByCodecName(name) }.getOrNull() ?: continue
            try {
                // why: a decoder that refuses the format (a profile it lacks) leaves the next one to try
                val bitmap = runCatching { decodeWith(codec, format, sample.duplicate(), timeUs) }.getOrNull() ?: continue
                return Keyframe(bitmap, name)
            } finally {
                codec.release()
            }
        }
        return null
    }

    /** Queues the keyframe and the end of the stream, so the decoder hands the picture out without waiting for more input. */
    private fun decodeWith(codec: MediaCodec, format: MediaFormat, sample: ByteBuffer, timeUs: Long): Bitmap? {
        codec.configure(format, null, null, 0)
        codec.start()
        var queued = 0
        val info = MediaCodec.BufferInfo()
        val deadline = SystemClock.elapsedRealtime() + DECODE_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (queued < 2) {
                val input = codec.dequeueInputBuffer(DEQUEUE_US)
                if (input >= 0) {
                    if (queued == 0) {
                        val size = sample.remaining()
                        checkNotNull(codec.getInputBuffer(input)).put(sample)
                        codec.queueInputBuffer(input, 0, size, timeUs, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                    } else {
                        codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    }
                    queued++
                }
            }
            val output = codec.dequeueOutputBuffer(info, DEQUEUE_US)
            if (output < 0) continue
            val picture = if (info.size > 0) codec.getOutputImage(output)?.use { toBitmap(it, codec.outputFormat) } else null
            codec.releaseOutputBuffer(output, false)
            if (picture != null || (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return picture
        }
        return null
    }

    private fun toBitmap(image: Image, format: MediaFormat): Bitmap {
        val crop = image.cropRect
        val outWidth = minOf(width, crop.width())
        val outHeight = maxOf(1, crop.height() * outWidth / crop.width())
        val standard = if (format.containsKey(MediaFormat.KEY_COLOR_STANDARD)) format.getInteger(MediaFormat.KEY_COLOR_STANDARD) else 0
        val bt601 = standard == MediaFormat.COLOR_STANDARD_BT601_PAL || standard == MediaFormat.COLOR_STANDARD_BT601_NTSC || (standard == 0 && crop.height() <= SD_HEIGHT)
        val (y, u, v) = image.planes.map { YuvPlane(it.buffer, it.rowStride, it.pixelStride) }
        val pixels = yuvToArgb(y, u, v, PixelBox(crop.left, crop.top, crop.width(), crop.height()), outWidth, outHeight, bt601)
        return Bitmap.createBitmap(pixels, outWidth, outHeight, Bitmap.Config.ARGB_8888)
    }

    /** [frame] turned by [degrees] clockwise, as the stream asks to be shown. */
    private fun rotated(frame: Keyframe, degrees: Int): Keyframe {
        if (degrees % 360 == 0) return frame
        val b = frame.bitmap
        val turned = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
        if (turned !== b) b.recycle()
        return Keyframe(turned, frame.decoder)
    }

    /** The decoders of [mime], software ones first. */
    private fun decodersFor(mime: String): List<String> = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        .filter { info -> !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
        .sortedBy { !it.isSoftwareOnly }
        .map { it.name }
}
