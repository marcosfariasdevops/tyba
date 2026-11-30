package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Decodes a small frame of the loaded source from data the engine already holds (mpv's demuxer cache, Media3's playback cache).
 * It never reads the network: where that data is gone it returns null.
 */
public fun interface FrameGrabber<F : Any> {
    /** A frame at or shortly before [millis] (the keyframe before it is enough), or null. */
    public suspend fun grab(millis: Long): F?
}

/** True when [millis] lies in the part of the timeline the seek bar paints as buffered: from [seekableStartMillis] up to [bufferedMillis]. */
public fun bufferedAt(millis: Long, seekableStartMillis: Long, bufferedMillis: Long): Boolean = millis in seekableStartMillis..bufferedMillis

/** The [capacity] most recently used values by key; reading a key makes it the most recent. */
internal class RecentFrames<F : Any>(private val capacity: Int) {
    private val map = LinkedHashMap<Long, F>()

    operator fun get(key: Long): F? = map.remove(key)?.also { map[key] = it }

    operator fun set(key: Long, value: F) {
        map.remove(key)
        map[key] = value
        while (map.size > capacity) map.remove(map.keys.first())
    }

    val keys: List<Long> get() = map.keys.toList()
}

/**
 * The frame preview above the seek bar for one source. [show] the pointed time while the bar is hovered or dragged and [hide] it after;
 * [frame] is what to draw. Times are rounded down to [stepMillis], the last [capacity] frames are kept, and while a grab runs only the
 * latest request waits behind it, at least [gapMillis] after the previous one, so a fast drag asks for a few frames, not one per pixel.
 * [run] does the grabbing; it runs for as long as the preview is in use.
 */
public class SeekPreview<F : Any>(
    private val grabber: FrameGrabber<F>,
    private val stepMillis: Long = 1_000,
    capacity: Int = 32,
    private val gapMillis: Long = 60,
) {
    private val recent = RecentFrames<F>(capacity)
    private val wanted = MutableStateFlow<Long?>(null)
    private val _frame = MutableStateFlow<F?>(null)

    /** The frame for the pointed time; while the next one loads it keeps the last one, and it is null over an unbuffered time. */
    public val frame: StateFlow<F?> = _frame.asStateFlow()

    /** Points the preview at [millis]; an unbuffered time (see [bufferedAt]) shows no frame and asks for none. */
    public fun show(millis: Long, seekableStartMillis: Long, bufferedMillis: Long) {
        if (!bufferedAt(millis, seekableStartMillis, bufferedMillis)) return hide()
        val step = millis - millis.mod(stepMillis)
        recent[step]?.let { _frame.value = it }
        wanted.value = step
    }

    public fun hide() {
        wanted.value = null
        _frame.value = null
    }

    /** Grabs the frames [show] asks for, one at a time; cancel it to stop. */
    public suspend fun run() {
        // why: a StateFlow collector skips the values set while it was busy, so a drag past many steps during one grab asks only for the last
        wanted.collect { step ->
            if (step == null) return@collect
            val known = recent[step]
            val got = known ?: grabber.grab(step)?.also { recent[step] = it }
            // why: the pointer may have left the bar, or moved over an unbuffered time, while the frame was decoded
            if (wanted.value != null) _frame.value = got ?: _frame.value.takeIf { wanted.value != step }
            if (known == null) delay(gapMillis)
        }
    }
}
