package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import okio.Path
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Instant

public const val SAMPLE_EVERY_MILLIS: Long = 10_000

/**
 * The app's memory diagnostics: a history sampled in the background, markers anyone can add, and facts about the setup learned at run
 * time (the render API, the video decoder). Nothing here leaves the device; the user copies or exports a report (docs/performance.md).
 */
public object Diagnostics {
    @Volatile public var memory: MemoryHistory? = null
    private val probes = copyOnWriteList<MemoryProbe>(listOf(procStatusProbe(), heapProbe()))
    private val facts = concurrentMap<String, String>()

    @Volatile private var setup: () -> Map<String, String> = { emptyMap() }

    @Volatile private var dir: Path? = null

    private val fs = systemFileSystem()

    /** Opens the history in [dir] and marks the start of this run. [environment] is read at each report, after [facts]'s keys are known. File writes go through [writer]. */
    public fun open(dir: Path, writer: (() -> Unit) -> Unit = { it() }, environment: () -> Map<String, String>): MemoryHistory {
        this.dir = dir
        setup = environment
        return MemoryHistory(dir / "memory.log", writer = writer, fs = fs).also {
            memory = it
            it.mark(APP_START)
        }
    }

    /** A platform's own readings, added to every sample. */
    public fun addProbe(probe: MemoryProbe) {
        probes += probe
    }

    /** A fact about this run's setup for the report, such as `render` = `OPENGL`; the same [key] again replaces it. */
    public fun fact(key: String, value: String) {
        facts[key] = value
    }

    /** Notes what happened now, so a jump in the history can be tied to it. Does nothing before [open]. */
    public fun mark(text: String) {
        memory?.mark(text)
    }

    public fun sample(): Map<String, Long> = buildMap {
        probes.forEach { p -> val _ = runCatching { putAll(p.read()) } }
        // why: NMT sees only what the JVM allocates; the rest of the resident size is the native libraries' (Skia, mpv, QuickJS), roughly, since NMT counts committed and not resident pages
        val rss = get("rss")
        val nmt = get("nmt")
        if (rss != null && nmt != null) put("outside-jvm", rss - nmt)
    }

    /** Samples every [everyMillis] until [scope] ends. */
    public fun start(scope: CoroutineScope, everyMillis: Long = SAMPLE_EVERY_MILLIS, ioDispatcher: CoroutineDispatcher = Dispatchers.IO) {
        scope.launch(ioDispatcher) {
            while (true) {
                memory?.add(sample())
                delay(everyMillis)
            }
        }
    }

    /** Marks each item that opens in the player, whether it plays video, and the player closing. */
    public fun watchPlayback(nowPlaying: Flow<NowPlaying?>, scope: CoroutineScope) {
        scope.launch { observePlayback(nowPlaying) { mark(it.text) } }
    }

    public fun environment(): Map<String, String> = runCatching { setup() }.getOrDefault(emptyMap()) + facts.toList().sortedBy { it.first }.toMap()

    public fun report(now: Instant = Clock.System.now()): String = memoryReport(memory?.entries().orEmpty(), environment(), now)

    public fun export(now: Instant = Clock.System.now()): String = memoryExport(memory?.entries().orEmpty(), environment(), now)

    private val trackingFlag get() = dir?.let { it / "native-tracking" }

    /** Asks the desktop launcher for HotSpot's native memory tracking from the next start: the flag is a file it looks for. */
    public var nativeTrackingRequested: Boolean
        get() = trackingFlag?.let { fs.exists(it) } == true
        set(on) {
            val f = trackingFlag ?: return
            val _ = runCatching {
                if (on) {
                    f.parent?.let { fs.createDirectories(it) }
                    fs.writeText(f, "")
                } else {
                    fs.deleteQuietly(f)
                }
            }
        }

    // why: commonTest proves environment() through this process-wide singleton; reset its state between tests
    internal fun resetForTest() {
        facts.clear()
        setup = { emptyMap() }
        dir = null
        memory = null
    }
}
