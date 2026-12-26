package io.gitlab.marcosfariasdev.tyba.desktop

import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException

private const val LOCK_POLL_MILLIS = 50L

/** The lock of this file against every other start of the app, or null when another one still holds it after [waitMillis]. */
internal fun FileChannel.lockWithin(waitMillis: Long): FileLock? {
    val deadline = System.nanoTime() + waitMillis * 1_000_000
    while (true) {
        // why: inside one JVM a held lock throws instead of returning null
        val lock = try {
            tryLock()
        } catch (_: OverlappingFileLockException) {
            null
        }
        if (lock != null || System.nanoTime() > deadline) return lock
        Thread.sleep(LOCK_POLL_MILLIS)
    }
}
