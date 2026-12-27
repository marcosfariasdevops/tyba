package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FrameGrabber
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** What a [PreviewMpv] reports. */
public enum class PreviewEvent {
    NONE,

    /** The opened file's first picture is decoded. */
    PICTURE,

    /** The opened file cannot be played. */
    FAILED,
    OTHER,
}

/** A second libmpv that nobody sees or hears: paused, with small pictures, for the local clips of [CachedFrames] alone. */
public interface PreviewMpv {
    /** Starts it at the first call; false when it cannot run. */
    public fun start(): Boolean

    public fun load(path: String)

    /** The next event, waiting up to [wait] for one. */
    public fun next(wait: Duration): PreviewEvent

    /** The picture it stands at; null when there is none. */
    public fun picture(): RawPicture?

    /** Closes the file, and with it the decoder and its memory. */
    public fun stop()
}

/**
 * The seek bar's frames for a libmpv inside the app (docs/player.md): [dump] writes what the playing mpv holds from the keyframe before a
 * time into [clip], and [mpv] decodes the clip's first picture. Nothing reads the network; a time that is not held gives no frame. Runs on
 * [io], which must run one task at a time, as there is one clip and one [mpv].
 */
public class CachedFrames(
    private val dump: (Long, String) -> Boolean,
    private val mpv: PreviewMpv,
    private val clip: Path,
    private val io: CoroutineDispatcher,
    private val time: TimeSource = TimeSource.Monotonic,
) : FrameGrabber<RawPicture> {
    private val files = systemFileSystem()

    /** Starts [mpv] ahead of the first [grab], which would wait for it. */
    public suspend fun warm() {
        withContext(io) { mpv.start() }
    }

    // why: a phone without room cannot hold the clip, and an error would end the screen that asks
    override suspend fun grab(millis: Long): RawPicture? = withContext(io) { if (mpv.start()) runCatchingExceptions { cut(millis) }.getOrNull() else null }

    private fun cut(millis: Long): RawPicture? {
        clip.parent?.let(files::createDirectories)
        // why: mpv says nothing of a dump that fails, so a clip left by an app that ended could pass for this one
        files.delete(clip)
        return try {
            if (dump(millis, "$clip") && (files.metadataOrNull(clip)?.size ?: 0) > 0) firstPicture() else null
        } finally {
            files.delete(clip)
        }
    }

    private fun firstPicture(): RawPicture? {
        // why: the stop of the last clip leaves its events queued
        while (mpv.next(Duration.ZERO) != PreviewEvent.NONE) continue
        mpv.load("$clip")
        return try {
            if (decoded()) mpv.picture() else null
        } finally {
            mpv.stop()
        }
    }

    private fun decoded(): Boolean {
        val started = time.markNow()
        while (started.elapsedNow() < TIMEOUT) {
            when (mpv.next(WAIT)) {
                PreviewEvent.PICTURE -> return true
                PreviewEvent.FAILED -> return false
                PreviewEvent.NONE, PreviewEvent.OTHER -> Unit
            }
        }
        return false
    }
}

private val TIMEOUT = 1.seconds
private val WAIT = 50.milliseconds
