package io.gitlab.marcosfariasdev.tyba.desktop

import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE

private const val BESIDE = "beside-"

/**
 * The folder one open app keeps the data of its torrents in. Each app deletes whatever it finds there and does not use, so two that are open never have the
 * same one: it is this app's while it holds the lock, which the system gives back when the process ends, however it ends.
 */
internal class TorrentFolder private constructor(val dir: File, private val lock: FileLock?) : AutoCloseable {
    override fun close() {
        lock?.acquiredBy()?.close()
    }

    companion object {
        /** Takes the first folder no open app has: [cacheDir] itself, or one of its own inside. Deletes the others that nobody has. */
        fun take(cacheDir: File): TorrentFolder {
            cacheDir.mkdirs()
            var mine = 0
            val lock = try {
                generateSequence(0) { it + 1 }.firstNotNullOf { n -> hold(cacheDir, n)?.also { mine = n } }
            } catch (_: IOException) {
                // why: a file system without locks tells nobody apart, and an app that is alone, the common one, must still play
                return TorrentFolder(cacheDir, null)
            }
            val left = cacheDir.listFiles().orEmpty().mapNotNull { file -> file.name.removePrefix(BESIDE).toIntOrNull()?.takeIf { it != mine && file.name == "$BESIDE$it" } }
            left.forEach { n -> runCatching { hold(cacheDir, n) }.getOrNull()?.acquiredBy()?.use { folder(cacheDir, n).deleteRecursively() } }
            return TorrentFolder(folder(cacheDir, mine), lock)
        }

        private fun folder(cacheDir: File, n: Int) = if (n == 0) cacheDir else File(cacheDir, "$BESIDE$n")

        // why: the lock's file is never deleted, since an app that is about to lock it would then hold a file that nobody else sees
        private fun hold(cacheDir: File, n: Int): FileLock? {
            val channel = FileChannel.open(File(cacheDir, "torrents-$n.lock").toPath(), CREATE, WRITE)
            val held = try {
                channel.tryLock()
            } catch (_: OverlappingFileLockException) {
                null
            } catch (e: IOException) {
                channel.close()
                throw e
            }
            if (held == null) channel.close()
            return held
        }
    }
}
