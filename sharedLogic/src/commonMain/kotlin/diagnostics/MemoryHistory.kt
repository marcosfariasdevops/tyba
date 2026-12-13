package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.Executor
import kotlin.time.Clock
import kotlin.time.Instant

/** One line of the memory history: a [Sample] of named values or an [Event] that marks what happened. */
public sealed interface HistoryEntry {
    public val time: Instant

    /** Named readings in KB, except [THREADS], a count; keys keep the order the probes gave them. */
    public data class Sample(override val time: Instant, val values: Map<String, Long>) : HistoryEntry

    public data class Event(override val time: Instant, val text: String) : HistoryEntry
}

public const val THREADS: String = "threads"
public const val APP_START: String = "app start"

/**
 * The memory history kept in [file], one line per entry, so it outlives a restart (the run that grew is often the one that ended).
 * Holds the newest [keep] entries: 2500 is about 6 hours of samples at one per 10 s, with markers.
 * The constructor reads the file on the calling thread; every write goes through [writer], so an app keeps them off its main thread
 * with a single-thread executor (writes keep their order).
 */
public class MemoryHistory(
    private val file: File,
    private val keep: Int = 2500,
    private val clock: () -> Instant = { Clock.System.now() },
    private val writer: Executor = Executor { it.run() },
) {
    private val entries = ArrayDeque<HistoryEntry>()
    private val _changes = MutableStateFlow(0L)

    /** Bumps on every change, for a screen that follows the history live. */
    public val changes: StateFlow<Long> = _changes.asStateFlow()

    init {
        runCatching { if (file.exists()) file.forEachLine { line -> parseLine(line)?.let(entries::addLast) } }
        while (entries.size > keep) entries.removeFirst()
    }

    public fun add(values: Map<String, Long>, time: Instant = clock()): Unit = append(HistoryEntry.Sample(time, values))

    public fun mark(text: String, time: Instant = clock()): Unit = append(HistoryEntry.Event(time, text.replace(Regex("\\s+"), " ").trim()))

    public fun entries(): List<HistoryEntry> = synchronized(entries) { entries.toList() }

    public fun clear() {
        synchronized(entries) {
            entries.clear()
            writer.execute { runCatching { file.delete() } }
        }
        _changes.value++
    }

    private fun append(entry: HistoryEntry) {
        synchronized(entries) {
            entries.addLast(entry)
            // why: rewriting on every sample would wear the disk; the file may run a quarter over before it is cut back to [keep]
            if (entries.size > keep) entries.removeFirst()
            if (lineCount++ > keep + keep / 4) {
                val all = entries.joinToString("") { lineOf(it) + "\n" }
                lineCount = entries.size
                writer.execute { runCatching { file.also { it.parentFile?.mkdirs() }.writeText(all) } }
            } else {
                val line = lineOf(entry) + "\n"
                writer.execute { runCatching { file.also { it.parentFile?.mkdirs() }.appendText(line) } }
            }
        }
        _changes.value++
    }

    private var lineCount = entries.size
}

internal fun lineOf(e: HistoryEntry): String = when (e) {
    is HistoryEntry.Sample -> "s " + e.time.toEpochMilliseconds() + " " + e.values.entries.joinToString(" ") { "${it.key}=${it.value}" }
    is HistoryEntry.Event -> "e " + e.time.toEpochMilliseconds() + " " + e.text
}

internal fun parseLine(line: String): HistoryEntry? {
    val parts = line.split(' ', limit = 3)
    if (parts.size < 2) return null
    val time = parts[1].toLongOrNull()?.let(Instant::fromEpochMilliseconds) ?: return null
    val rest = parts.getOrElse(2) { "" }
    return when (parts[0]) {
        "s" -> HistoryEntry.Sample(
            time,
            rest.split(' ').mapNotNull { kv ->
                val k = kv.substringBefore('=', "")
                val v = kv.substringAfter('=', "").toLongOrNull()
                if (k.isEmpty() || v == null) null else k to v
            }.toMap(),
        )

        "e" -> HistoryEntry.Event(time, rest)

        else -> null
    }
}
