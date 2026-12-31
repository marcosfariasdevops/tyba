package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock

/** Where the picture is drawn. */
public enum class VideoPlace {
    /** On the app's screen. */
    APP,

    /** In the picture-in-picture window, over whatever is on the screen. */
    FLOATING,

    /** Nobody can see it: the sound goes on alone. */
    NOWHERE,
}

/**
 * [port] with the picture where somebody can see it: iOS stops an app that draws with the GPU in the background, so what draws in the app
 * cannot draw in the floating window, and with neither the picture is off. [move] changes what draws, while mpv has no picture; the
 * video track the engine chose meanwhile comes back after it.
 */
public class BackgroundVideo(private val port: MpvPort, private val move: (VideoPlace) -> Unit) : MpvPort by port {
    private val lock = newLock()
    private var wanted = "auto"
    private var onScreen = true
    private var floats = false
    private var place = VideoPlace.APP

    override fun set(name: String, value: String) {
        if (name != VIDEO) return port.set(name, value)
        lock.withLock {
            wanted = value
            if (place != VideoPlace.NOWHERE) port.set(VIDEO, value)
        }
    }

    /** The app left the screen. */
    public fun away(): Unit = lock.withLock {
        onScreen = false
        settle()
    }

    /** The app is on the screen again. */
    public fun back(): Unit = lock.withLock {
        onScreen = true
        settle()
    }

    /** The floating window opened, or closed. */
    public fun floating(open: Boolean): Unit = lock.withLock {
        floats = open
        settle()
    }

    private fun settle() {
        val next = when {
            floats -> VideoPlace.FLOATING
            onScreen -> VideoPlace.APP
            else -> VideoPlace.NOWHERE
        }
        if (next == place) return
        port.set(VIDEO, "no")
        move(next)
        place = next
        if (next != VideoPlace.NOWHERE) port.set(VIDEO, wanted)
    }
}

/** The size in pixels of the floating window's picture for a video of [width] by [height]: its shape, and small, since the processor draws it. */
public fun floatingSize(width: Int?, height: Int?): Pair<Int, Int> {
    if (width == null || height == null || width <= 0 || height <= 0) return FLOATING_SIDE to FLOATING_SIDE * 9 / 16
    val scale = minOf(1.0, FLOATING_SIDE.toDouble() / maxOf(width, height))
    return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
}

private const val VIDEO = "vid"
private const val FLOATING_SIDE = 960
