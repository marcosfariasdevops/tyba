package io.gitlab.marcosfariasdev.tyba.sharedlogic.crash

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.appendText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.FileSystem
import okio.Path
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Instant

private const val ERROR_LOG_FILE_BYTES: Long = 256 * 1024
private const val REPEAT_SILENCE_MILLIS = 60_000L

/**
 * A small rolling log for errors the app survives: [current] grows to [maxBytes], then it becomes the older file and a new one starts, so two files at most.
 * The same error repeated within a minute is written once, so a failing peer or source cannot fill it.
 */
public class ErrorLog(
    private val dir: Path,
    private val maxBytes: Long = ERROR_LOG_FILE_BYTES,
    private val clock: () -> Instant = { Clock.System.now() },
    private val fs: FileSystem = systemFileSystem(),
) {
    public val current: Path get() = dir / "errors.log"
    public val previous: Path get() = dir / "errors.1.log"

    /** The WireGuard tunnel's output of its current run, written by the tunnel itself; exported and deleted with the error log. */
    public val tunnel: Path get() = dir / "wireproxy.log"
    private val lock = newLock()
    private var lastKey: String? = null
    private var lastAt = 0L

    /** Writes [tag] and [e] (or just [message]) with the time. Never throws. */
    public fun log(tag: String, message: String, e: Throwable? = null) {
        lock.withLock {
            // why: the log is a diagnostic and must never turn a handled error into a crash, so nothing it throws leaves, an Error included; nothing here suspends, so there is no cancellation to pass on
            runCatchingContained {
                val now = clock()
                val key = "$tag|$message|${e?.let { it::class.simpleName }}"
                if (key != lastKey || now.toEpochMilliseconds() - lastAt >= REPEAT_SILENCE_MILLIS) {
                    lastKey = key
                    lastAt = now.toEpochMilliseconds()
                    fs.createDirectories(dir)
                    if ((fs.metadataOrNull(current)?.size ?: 0L) > maxBytes) {
                        fs.deleteQuietly(previous)
                        fs.atomicMove(current, previous)
                    }
                    fs.appendText(
                        current,
                        "$now [$tag] $message\n${e?.stackTraceToString()?.let { it.lines().take(12).joinToString("\n") + "\n" }.orEmpty()}",
                    )
                }
            }
        }
    }

    public fun files(): List<Path> = listOf(current, previous, tunnel).filter { fs.isFile(it) }

    public fun deleteAll() {
        fs.deleteQuietly(current)
        fs.deleteQuietly(previous)
        fs.deleteQuietly(tunnel)
    }
}

/** The one place the app and its error log are found from code that has no platform: set at startup by Android and the desktop. */
public object CrashReports {
    @Volatile public var store: CrashStore? = null

    @Volatile public var errors: ErrorLog? = null

    /** Opens both in [dir], the app's data directory. */
    public fun open(dir: Path, environment: () -> CrashEnvironment): CrashStore {
        errors = ErrorLog(dir / "logs")
        return CrashStore(dir / "crashes", environment).also { store = it }
    }

    /** Records an error that was caught and handled, for the user to export if it keeps happening. */
    public fun error(tag: String, e: Throwable) {
        errors?.log(tag, e.message ?: e::class.simpleName.orEmpty(), e)
    }

    /** Everything to export: reports and error log files as one zip. */
    public fun exportAll(): ByteArray? = store?.zip(null, errors?.files().orEmpty())

    public fun deleteAll() {
        store?.deleteAll()
        errors?.deleteAll()
    }
}
