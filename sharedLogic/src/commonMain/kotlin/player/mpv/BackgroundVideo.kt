package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock

/**
 * [port] with the picture off while nobody can see it: iOS stops an app that draws in the background, and the sound goes on without one.
 * The video track the engine chose meanwhile comes back with [back].
 */
public class BackgroundVideo(private val port: MpvPort) : MpvPort by port {
    private val lock = newLock()
    private var wanted = "auto"
    private var away = false

    override fun set(name: String, value: String) {
        if (name != VIDEO) return port.set(name, value)
        lock.withLock {
            wanted = value
            if (!away) port.set(VIDEO, value)
        }
    }

    /** Turns the picture off; the screen is gone. */
    public fun away(): Unit = lock.withLock {
        if (away) return@withLock
        away = true
        port.set(VIDEO, "no")
    }

    /** Turns the picture the engine wants on again. */
    public fun back(): Unit = lock.withLock {
        if (!away) return@withLock
        away = false
        port.set(VIDEO, wanted)
    }
}

private const val VIDEO = "vid"
