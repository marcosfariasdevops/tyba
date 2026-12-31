package io.gitlab.marcosfariasdev.tyba.desktop

import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException

private const val LOCK_POLL_MILLIS = 50L

/** The lock of this file against every other start of the app, or null when another one still holds it after [waitMillis]. */
internal fun FileChannel.lockWithin(waitMillis: Long): FileLock? {
    val deadline = System.nanoTime() + waitMillis * 1_000_000
    while (true) {
        val lock = lockNow()
        if (lock != null || System.nanoTime() > deadline) return lock
        Thread.sleep(LOCK_POLL_MILLIS)
    }
}

/** [lockWithin] for a coroutine: the wait holds no thread and ends when it is cancelled. Closing the channel is what frees the lock, also then. */
internal suspend fun FileChannel.awaitLock(waitMillis: Long): FileLock? = lockNow() ?: withTimeoutOrNull(waitMillis) {
    var lock: FileLock? = null
    while (lock == null) {
        delay(LOCK_POLL_MILLIS)
        lock = lockNow()
    }
    lock
}

private fun FileChannel.lockNow(): FileLock? = try {
    tryLock()
} catch (_: OverlappingFileLockException) {
    // why: inside one JVM a held lock throws instead of returning null
    null
}
