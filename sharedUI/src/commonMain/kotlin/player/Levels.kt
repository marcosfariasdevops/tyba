package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/**
 * The screen brightness and the system volume that the drags on the fullscreen video set, each a level in 0..1.
 * [system] says whether a call targets the system's setting (the user's choice) or the app only.
 */
interface Levels {
    /** True where brightness and volume can be the system's (Android), so the settings offer app only or system. */
    val offersSystem: Boolean get() = false

    /** The black overlay's alpha over the video, 0 where brightness changes the screen instead. */
    val videoDim: Float get() = 0f

    /** The brightness a drag starts from: the level this session set, else the screen's. */
    fun brightness(system: Boolean): Float

    fun setBrightness(level: Float, system: Boolean)

    /** The expanded player shows or goes: an app-only brightness holds only while it shows. */
    fun playerShown(shown: Boolean, system: Boolean) {}

    /** The system's media volume, or null where the player's own volume is the only one. */
    fun systemVolume(): Float? = null

    fun setSystemVolume(level: Float) {}

    /** Whether the app may write the system brightness; when not, asks the user for the permission and returns false. */
    fun requestSystemBrightness(): Boolean = false
}

/** Brightness that can only dim the video, with a black overlay, and is kept for the app session: the desktop's. */
class VideoDim : Levels {
    private var level by mutableFloatStateOf(1f)
    override val videoDim: Float get() = dimAlpha(level)
    override fun brightness(system: Boolean): Float = level
    override fun setBrightness(level: Float, system: Boolean) {
        this.level = level.coerceIn(0f, 1f)
    }
}

// why: fully black would look like a broken video, so the lowest level still shows it
private const val MAX_DIM = 0.85f

/** The overlay alpha for a brightness [level]: 0 at full, [MAX_DIM] at none, never brighter than the video. */
fun dimAlpha(level: Float): Float = (1f - level.coerceIn(0f, 1f)) * MAX_DIM

/** A drag's level: [start] moved by [fraction] of the video's height, kept in 0..1. */
fun dragLevel(start: Float, fraction: Float): Float = (start + fraction).coerceIn(0f, 1f)

/** A [level] as one of the system's [max] + 1 steps, such as a stream's volume index or a 0..255 brightness. */
fun levelToSteps(level: Float, max: Int): Int = (level.coerceIn(0f, 1f) * max).roundToInt()

/** The level of [steps] out of [max]. */
fun stepsToLevel(steps: Int, max: Int): Float = if (max <= 0) 0f else (steps.toFloat() / max).coerceIn(0f, 1f)
