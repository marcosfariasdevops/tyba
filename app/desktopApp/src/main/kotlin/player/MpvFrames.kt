package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File

/** Decodes the first picture of the local [video] into a small JPEG at [out]; false when it has none. Tests replace it. */
internal fun interface PreviewDecoder {
    fun firstFrame(video: File, out: File): Boolean

    /** Starts what [firstFrame] needs ahead of the first hover; the default has nothing to start. */
    fun warm() {}
}

/**
 * The seek bar's frames on desktop (docs/player.md): [dump] writes mpv's demuxer cache from the keyframe before a time into a clip, and [decoder]
 * reads the clip's first picture. Nothing reads the network; a time mpv no longer holds gives no frame. Runs on [io], which must run one
 * task at a time, as the clip and the frame are one file each in [dir].
 */
internal class MpvFrames(
    private val dump: (Long, File) -> Boolean,
    private val decoder: PreviewDecoder,
    private val dir: File,
    private val io: CoroutineDispatcher,
) : FrameGrabber<ByteArray> {
    /** Starts the decoder on [io], so the first hover does not wait for it. */
    suspend fun warm() = withContext(io) { decoder.warm() }

    override suspend fun grab(millis: Long): ByteArray? = withContext(io) {
        dir.mkdirs()
        val clip = File(dir, "clip.mkv")
        val shot = File(dir, "frame.jpg")
        shot.delete()
        val ok = dump(millis, clip) && decoder.firstFrame(clip, shot)
        clip.delete()
        if (ok && shot.isFile) shot.readBytes().also { shot.delete() } else null
    }
}
