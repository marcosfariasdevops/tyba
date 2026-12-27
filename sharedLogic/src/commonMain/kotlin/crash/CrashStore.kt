package io.gitlab.marcosfariasdev.tyba.sharedlogic.crash

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.maxMemoryBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.isFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.listFiles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.readText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.zipEntriesToBytes
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.char
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import okio.FileSystem
import okio.Path
import kotlin.time.Clock
import kotlin.time.Instant

/** What a report says about the app and the device it ran on. */
public data class CrashEnvironment(val appVersion: String, val os: String, val device: String)

/** One saved crash: its file [name], when it happened and the first line of its stack trace. */
public data class CrashReport(val name: String, val time: Instant, val summary: String)

public const val CRASH_REPORTS_KEPT: Int = 20

private val stamp = LocalDateTime.Format {
    year()
    monthNumber()
    day()
    char('T')
    hour()
    minute()
    second()
    secondFraction(3)
    char('Z')
}
private const val PENDING = "pending"

/**
 * One text file per crash in [dir], named by its time, keeping the newest [CRASH_REPORTS_KEPT]. Nothing here leaves the device: the user exports reports.
 * [environment] is read at each crash, so a value that loads late (the app version) is used once it is there.
 */
public class CrashStore(
    private val dir: Path,
    private val environment: () -> CrashEnvironment,
    private val clock: () -> Instant = { Clock.System.now() },
    private val fs: FileSystem = systemFileSystem(),
) {
    public val directory: Path get() = dir

    /** Writes [e] as a new report and marks it as not yet shown to the user. Returns its name, or null when the disk refuses. Never throws. */
    public fun record(thread: String, e: Throwable, heapCapMb: Long = maxMemoryBytes() / (1024 * 1024)): String? = runCatchingContained {
        // why: saving a report must never throw out of the handler that is reporting a crash, an Error included (the crash may be an out of memory); nothing here suspends, so there is no cancellation to pass on
        fs.createDirectories(dir)
        val now = clock()
        val env = environment()
        var file = dir / "crash-${now.toLocalDateTime(TimeZone.UTC).format(stamp)}.txt"
        var n = 1
        while (fs.exists(file)) file = dir / "crash-${now.toLocalDateTime(TimeZone.UTC).format(stamp)}-${n++}.txt"
        fs.writeText(
            file,
            "tyba crash report\ntime: $now\napp: ${env.appVersion}\nos: ${env.os}\ndevice: ${env.device}\nthread: $thread\nheap cap: $heapCapMb MB\n\n${e.stackTraceToString()}",
        )
        fs.writeText(dir / PENDING, "")
        prune()
        file.name
    }.getOrNull()

    /** The saved reports, newest first. */
    public fun reports(): List<CrashReport> = files().mapNotNull { f ->
        runCatching {
            val time = LocalDateTime.parse(f.name.removePrefix("crash-").substringBefore('.').substringBefore('-'), stamp).toInstant(TimeZone.UTC)
            CrashReport(f.name, time, summaryOf(fs.readText(f)))
        }.getOrNull()
    }

    /** The full text of report [name], or null when it is gone. */
    public fun read(name: String): String? = files().firstOrNull { it.name == name }?.let { fs.readText(it) }

    /** True from a crash until [acknowledge]: the next start tells the user. */
    public fun hasUnseen(): Boolean = fs.exists(dir / PENDING)

    public fun acknowledge() {
        fs.deleteQuietly(dir / PENDING)
    }

    public fun deleteAll() {
        files().forEach { fs.deleteQuietly(it) }
        acknowledge()
    }

    /** A zip of report [names] (all when null) and the error log kept beside them. */
    public fun zip(names: Set<String>? = null, extra: List<Path> = emptyList()): ByteArray = zipEntriesToBytes(
        (files().filter { names == null || it.name in names } + extra.filter { fs.isFile(it) }).map { f -> f.name to fs.read(f) { readByteArray() } },
    )

    private fun files(): List<Path> = fs.listFiles(dir).filter { it.name.startsWith("crash-") && it.name.endsWith(".txt") }.sortedByDescending { it.name }

    private fun prune() = files().drop(CRASH_REPORTS_KEPT).forEach { fs.deleteQuietly(it) }
}

internal fun summaryOf(report: String): String = report.substringAfter("\n\n", "").lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
