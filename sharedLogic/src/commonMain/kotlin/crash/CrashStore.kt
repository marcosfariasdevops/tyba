package io.gitlab.marcosfariasdev.tyba.sharedlogic.crash

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.char
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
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
public class CrashStore(private val dir: File, private val environment: () -> CrashEnvironment, private val clock: () -> Instant = { Clock.System.now() }) {
    public val directory: File get() = dir

    /** Writes [e] as a new report and marks it as not yet shown to the user. Returns its name, or null when the disk refuses. Never throws. */
    public fun record(thread: String, e: Throwable, heapCapMb: Long = Runtime.getRuntime().maxMemory() / (1024 * 1024)): String? = try {
        dir.mkdirs()
        val now = clock()
        val env = environment()
        var file = File(dir, "crash-${now.toLocalDateTime(TimeZone.UTC).format(stamp)}.txt")
        var n = 1
        while (file.exists()) file = File(dir, "crash-${now.toLocalDateTime(TimeZone.UTC).format(stamp)}-${n++}.txt")
        file.writeText(
            "tyba crash report\ntime: $now\napp: ${env.appVersion}\nos: ${env.os}\ndevice: ${env.device}\nthread: $thread\nheap cap: $heapCapMb MB\n\n${e.stackTraceToString()}",
        )
        File(dir, PENDING).writeText("")
        prune()
        file.name
    } catch (_: Throwable) {
        // why: saving a report must never throw out of the handler that is reporting a crash
        null
    }

    /** The saved reports, newest first. */
    public fun reports(): List<CrashReport> = files().mapNotNull { f ->
        runCatching {
            val time = LocalDateTime.parse(f.name.removePrefix("crash-").substringBefore('.').substringBefore('-'), stamp).toInstant(TimeZone.UTC)
            CrashReport(f.name, time, summaryOf(f.readText()))
        }.getOrNull()
    }

    /** The full text of report [name], or null when it is gone. */
    public fun read(name: String): String? = files().firstOrNull { it.name == name }?.readText()

    /** True from a crash until [acknowledge]: the next start tells the user. */
    public fun hasUnseen(): Boolean = File(dir, PENDING).exists()

    public fun acknowledge() {
        File(dir, PENDING).delete()
    }

    public fun deleteAll() {
        files().forEach { it.delete() }
        acknowledge()
    }

    /** A zip of report [names] (all when null) and the error log kept beside them. */
    public fun zip(names: Set<String>? = null, extra: List<File> = emptyList()): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            (files().filter { names == null || it.name in names } + extra.filter { it.isFile }).forEach { f ->
                zip.putNextEntry(ZipEntry(f.name))
                zip.write(f.readBytes())
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun files(): List<File> = dir.listFiles { f -> f.isFile && f.name.startsWith("crash-") && f.name.endsWith(".txt") }.orEmpty().sortedByDescending { it.name }

    private fun prune() = files().drop(CRASH_REPORTS_KEPT).forEach { it.delete() }
}

internal fun summaryOf(report: String): String = report.substringAfter("\n\n", "").lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
