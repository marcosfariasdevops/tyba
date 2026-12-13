package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.crashDiagnosticsFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.readText
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/** Reads some of the process's memory figures, in KB (a count for [THREADS]). Returns nothing it cannot read; never throws. */
public fun interface MemoryProbe {
    public fun read(): Map<String, Long>
}

private val statusKeys = linkedMapOf(
    "VmRSS" to "rss",
    "RssAnon" to "anon",
    "RssFile" to "file",
    "RssShmem" to "shmem",
    "VmHWM" to "peak",
    "VmSwap" to "swap",
    "Threads" to THREADS,
)

/** The figures of a Linux `/proc/<pid>/status`: resident total and its anonymous, file and shared parts, the peak, swap and threads. */
public fun parseProcStatus(text: String): Map<String, Long> {
    val found = HashMap<String, Long>()
    text.lineSequence().forEach { line ->
        val key = statusKeys[line.substringBefore(':')] ?: return@forEach
        line.substringAfter(':').trim().substringBefore(' ').toLongOrNull()?.let { found[key] = it }
    }
    return statusKeys.values.mapNotNull { k -> found[k]?.let { k to it } }.toMap()
}

/** Linux and Android: `/proc/self/status`. Empty where there is no such file. */
public fun procStatusProbe(file: Path = "/proc/self/status".toPath(), fs: FileSystem = crashDiagnosticsFileSystem()): MemoryProbe = MemoryProbe {
    runCatching { if (fs.exists(file)) parseProcStatus(fs.readText(file)) else emptyMap() }.getOrDefault(emptyMap())
}

/** The Java heap as the runtime sees it: in use, committed and its cap. */
public fun heapProbe(runtime: Runtime = Runtime.getRuntime()): MemoryProbe = MemoryProbe {
    val total = runtime.totalMemory()
    mapOf("heap" to (total - runtime.freeMemory()) / 1024, "heap-committed" to total / 1024, "heap-max" to runtime.maxMemory() / 1024)
}

private val nmtTotal = Regex("""^Total: reserved=(\d+)KB, committed=(\d+)KB""")
private val nmtCategory = Regex("""^-\s+(.+?) \(reserved=(\d+)KB, committed=(\d+)KB""")

/**
 * The committed KB of a HotSpot Native Memory Tracking summary (`VM.native_memory summary scale=KB`): `nmt` for the total and
 * `nmt.<category>` for each category of at least [minKb], so a sample line stays short.
 */
public fun parseNmtSummary(text: String, minKb: Long = 1024): Map<String, Long> {
    val out = LinkedHashMap<String, Long>()
    text.lineSequence().forEach { line ->
        nmtTotal.find(line)?.let {
            out["nmt"] = it.groupValues[2].toLong()
            return@forEach
        }
        nmtCategory.find(line)?.let { m ->
            val kb = m.groupValues[3].toLong()
            if (kb >= minKb) out["nmt." + m.groupValues[1].trim().lowercase().replace(' ', '-')] = kb
        }
    }
    return out
}
