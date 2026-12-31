package io.gitlab.marcosfariasdev.tyba.desktop.verify

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import coil3.PlatformContext
import coil3.SingletonImageLoader
import io.gitlab.marcosfariasdev.tyba.desktop.TestApp
import io.gitlab.marcosfariasdev.tyba.desktop.shots.ShotsPlatform
import io.gitlab.marcosfariasdev.tyba.desktop.shots.card
import io.gitlab.marcosfariasdev.tyba.desktop.shots.click
import io.gitlab.marcosfariasdev.tyba.desktop.shots.clickDesc
import io.gitlab.marcosfariasdev.tyba.desktop.shots.expectCard
import io.gitlab.marcosfariasdev.tyba.desktop.shots.expectText
import io.gitlab.marcosfariasdev.tyba.desktop.shots.historyStats
import io.gitlab.marcosfariasdev.tyba.desktop.shots.library
import io.gitlab.marcosfariasdev.tyba.desktop.shots.openSubscriptions
import io.gitlab.marcosfariasdev.tyba.desktop.shots.pickChip
import io.gitlab.marcosfariasdev.tyba.desktop.shots.scrollToText
import io.gitlab.marcosfariasdev.tyba.desktop.shots.settings
import io.gitlab.marcosfariasdev.tyba.desktop.shots.settle
import io.gitlab.marcosfariasdev.tyba.desktop.shots.tap
import io.gitlab.marcosfariasdev.tyba.desktop.shots.type
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MemoryBackupFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.sampleMihonBackup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.FilePick
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.LocalFilePick
import io.gitlab.marcosfariasdev.tyba.testing.AppFixture
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.OfflineOfficialRepo
import io.gitlab.marcosfariasdev.tyba.testing.Showcase
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.Thumbs
import io.gitlab.marcosfariasdev.tyba.testing.plus
import io.gitlab.marcosfariasdev.tyba.testing.upcomingShowcase
import jdk.jfr.Configuration
import jdk.jfr.Recording
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.setMain
import okio.Path.Companion.toOkioPath
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.management.ManagementFactory
import java.util.Locale
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.math.sign
import kotlin.test.AfterTest
import kotlin.test.Test
import androidx.compose.ui.test.click as mouseClick

/**
 * Main for a journey whose steps run on the Swing event thread: work started there runs at once, as Unconfined did (lifecycle's
 * main-thread check blocks on Main from that thread); work resumed from a worker (Coil's results, which zoomimage handles) waits in [queue],
 * on the test clock, and runs on the event thread when the clock moves, since zoomimage refuses any other thread (docs/reader.md).
 */
private class EventThreadMain(private val queue: CoroutineDispatcher) : MainCoroutineDispatcher() {
    override val immediate: MainCoroutineDispatcher get() = this
    override fun isDispatchNeeded(context: CoroutineContext): Boolean = !SwingUtilities.isEventDispatchThread()
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (SwingUtilities.isEventDispatchThread()) block.run() else queue.dispatch(context, block)
    }
}

private const val BULK_COPIES = 15
private const val DAY = 86_400_000L
private const val SWITCH_FRAMES = 60
private const val FLING_FRAMES = 12
private const val TURN_FRAMES = 20
private const val BULK_HISTORY = 240
private const val BYTES_PER_MB = 1_048_576L
private const val KB = 1_024L
private const val HEAD_FRAMES = 10
private const val FLING_SHARE = 0.8f
private const val FRAME_BUDGET_US = 16_000L
private const val NANOS_PER_MICRO = 1_000L
private const val MICROS_PER_MILLI = 1_000L
private const val P95 = 0.95

/**
 * Runs one journey file against the real App, the way a user moves through it: see .agents/skills/verify-tyba/SKILL.md for the
 * commands. Writes transcript.txt, a PNG and a semantics tree per `shot`, and keeps the journey's library as library.db.
 * Run with `.agents/skills/verify-tyba/scripts/journey.sh <file>` (the :app:desktopApp:journey task; excluded from `check`).
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class Journey {
    private val threads = TestThreads()

    // why: journey.sh writes the run's request (file, out, jfr, absolute paths) to the file the task names, so the values never key the
    // configuration cache (#1243); the request is consumed, so a bare :app:desktopApp:journey run fails instead of replaying the last one
    private val request = Properties().apply {
        val path = File(checkNotNull(System.getProperty("journey.request")) { "journey.request is not set: run through the :app:desktopApp:journey task" })
        check(path.isFile) { "no journey request at $path: run .agents/skills/verify-tyba/scripts/journey.sh" }
        path.reader().use { load(it) }
        path.delete()
    }
    private val file = File(checkNotNull(request.getProperty("file")) { "no journey file in the request" })
    private val out = File(checkNotNull(request.getProperty("out")) { "no evidence directory in the request" }).apply { mkdirs() }
    private val fixtures = File(checkNotNull(System.getProperty("fixtures.dir")))
    private val transcript = File(out, "transcript.txt")
    private var shots = 0

    private fun log(line: String) {
        println("journey: $line")
        transcript.appendText(line + "\n")
    }

    private class Size(val w: Int, val h: Int, val density: Float, val desktop: Boolean)
    private val sizes = mapOf("phone" to Size(411, 891, 2f, false), "tablet" to Size(840, 1100, 1f, false), "desktop" to Size(1440, 900, 1f, true))

    // why: the shots' scripted chat, so a live item's chat fills without a socket
    private val scriptedChat = ChatConnector {
        val lines = File(fixtures, "fake-channel/chat-frames.txt").readLines().filter { it.isNotBlank() }
        val ch = Channel<String>(Channel.UNLIMITED).also { c -> lines.forEach { c.trySend(it) } }
        object : ChatConnection {
            override val frames: ReceiveChannel<String> = ch
            override suspend fun send(frame: String) {}
            override suspend fun close() {}
        }
    }

    /**
     * A finished download of Fixture Comic chapter 1 under [location]: three pages (the source has six, so the reader showing three proves
     * it read the folder) and its pages.json, the layout the download manager leaves (ADR 0010).
     */
    private suspend fun seedChapterDownload(db: TybaDatabase, location: File) {
        val dir = File(location, "Fixture Comic - Ch 1").apply {
            deleteRecursively()
            mkdirs()
        }
        val names = (1..3).map { "%03d.png".format(Locale.ROOT, it) }
        names.forEachIndexed { i, name ->
            val img = BufferedImage(1000, 1500, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.paint = java.awt.Color(40 + i * 30, 90, 160 - i * 30)
            g.fillRect(0, 0, 1000, 1500)
            // why: noise keeps the PNG a few MB, so the row reads a real size and not "0 MB"
            val noise = java.util.Random(i.toLong())
            for (y in 300 until 1500) for (x in 0 until 1000) if (noise.nextInt(3) == 0) img.setRGB(x, y, noise.nextInt(0x1000000))
            g.color = java.awt.Color.WHITE
            for (b in 0..i) g.fillRect(60 + b * 90, 60, 50, 200)
            g.dispose()
            ImageIO.write(img, "png", File(dir, name))
        }
        File(dir, "pages.json").writeText("""{"pages":[${names.joinToString(",") { """{"file":"$it","width":1000,"height":1500}""" }}]}""")
        val size = dir.listFiles().sumOf { it.length() }
        db.downloads().upsert(
            DownloadEntry(
                "fake-channel", "cm1-c1", ContentType.COMIC, "Chapter 1", "https://fake-channel.example.com/comic/cm1-c1", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE,
                path = dir.path, sizeBytes = size, pagesDone = 3, pageCount = 3, createdAtMillis = System.currentTimeMillis(), completedAtMillis = System.currentTimeMillis(),
                entry = EntryRef("cm1", "Fixture Comic", null, 1, 1.0),
            ),
        )
    }

    @AfterTest fun closeThreads() = threads.close()

    @Test
    fun run() {
        transcript.writeText("")
        val steps = file.readLines().mapIndexed { i, l -> i + 1 to l.substringBefore(" #").trim() }.filter { (_, l) -> l.isNotEmpty() && !l.startsWith("#") }
        val header = steps.takeWhile { (_, l) -> l.startsWith("size ") || l.startsWith("seed ") }.associate { (_, l) -> l.substringBefore(' ') to l.substringAfter(' ').trim() }
        val size = sizes[header["size"] ?: "desktop"] ?: error("size must be one of ${sizes.keys}")
        val seed = header["seed"] ?: "showcase"
        require(seed in setOf("showcase", "showcase+chapter", "showcase+bulk", "showcase+upcoming", "empty", "first-run")) { "seed must be showcase, showcase+chapter, showcase+bulk, showcase+upcoming, empty or first-run" }
        log("journey ${file.path} size=${header["size"] ?: "desktop"} seed=$seed")

        val scheduler = TestCoroutineScheduler()
        // why: effect coroutines (rememberCoroutineScope) resume on the event thread when the clock moves, as on the App's Swing Main; an
        // unconfined one resumed on Room's thread, where navigating after a suspend call (a new media link opening its page) throws
        val composition = StandardTestDispatcher(scheduler)
        Dispatchers.setMain(EventThreadMain(StandardTestDispatcher(scheduler)))
        val work = File(out, ".work").apply { mkdirs() }
        val dbFile = File(out, "library.db").apply {
            delete()
            File(path + "-wal").delete()
            File(path + "-shm").delete()
        }
        val db = Room.databaseBuilder<TybaDatabase>(dbFile.path).setDriver(BundledSQLiteDriver()).build()
        val platform = ShotsPlatform()
        val fixture = AppFixture(
            db,
            platform.engine,
            FakeDownloadHost(listOf(DownloadLocation(File(out, "downloads").path))),
            threads.scope(),
            newGraph = { d, clock -> TestGraph(d, scope = threads.scope(), clock = clock, chatConnector = scriptedChat, cacheDir = work.toOkioPath()) },
        )
        val thumbs = Thumbs(File(work, "thumbs"))
        val showcase = Showcase(thumbs)
        if (seed.startsWith("showcase")) runBlocking { fixture.seed(showcase.all(fixtures, File(work, "comic")) + Showcase.stableLook) }
        // why: forty uploads fit in a few screens; the frame timings of a long scroll need a feed as long as a real one
        if (seed == "showcase+bulk") {
            runBlocking {
                val bulk = (1..BULK_COPIES).flatMap { k -> showcase.items.map { it.copy(itemId = "${it.itemId}-b$k", publishedAtMillis = it.publishedAtMillis?.minus(k * DAY)) } }
                db.feed().upsertAll(bulk)
                // why: History's grid needs as many rows as a year of use for its scroll timings to mean anything
                val now = System.currentTimeMillis()
                bulk.take(BULK_HISTORY).forEachIndexed { i, it -> fixture.at(now - (i + 1) * DAY / 4) { history.recordProgress(it.toPlayItem(), 60_000, 600_000, live = false) } }
            }
        }
        if (seed == "showcase+upcoming") runBlocking { fixture.seed(upcomingShowcase(thumbs, System.currentTimeMillis())) }
        if (seed == "showcase+chapter") runBlocking { seedChapterDownload(db, File(out, "downloads")) }
        // why: a new library is empty but for the official repo, which the start-up below never adds; an offline stand-in answers for it
        val official = if (seed == "first-run") OfflineOfficialRepo(fixture.graph, fixtures).also { runBlocking { it.add() } } else null
        // why: App's start-up feed refresh would reach the network; the journey runs offline on the seeded rows
        fixture.graph.startup.start(CoroutineScope(Job().apply { cancel() }), backupFolder = MemoryBackupFolder())
        val ui = PlayerUi(fixture.graph.watchTogether, fixture.controller, platform, fixture.downloads)
        var failure: Throwable? = null
        // why: JOURNEY_JFR=1 (journey.sh) profiles the steps alone, without the seeding, into journey.jfr beside the evidence
        val recording = if (request.getProperty("jfr").toBoolean()) Recording(Configuration.getConfiguration("profile")).apply { start() } else null
        try {
            onEventThread {
                runDesktopComposeUiTest((size.w * size.density).toInt(), (size.h * size.density).toInt(), effectContext = composition) {
                    val owner = object : LifecycleOwner {
                        val reg = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
                        override val lifecycle: Lifecycle get() = reg
                    }
                    val start = System.nanoTime()
                    setContent { CompositionLocalProvider(LocalDensity provides Density(size.density), LocalLifecycleOwner provides owner, LocalFilePick provides journeyPick) { TestApp(fixture.graph, ui, desktop = if (size.desktop) DesktopUi() else null, newUser = official != null, extensions = official ?: fixture.graph.extensions) } }
                    waitForIdle()
                    startup = (System.nanoTime() - start) / NANOS_PER_MICRO
                    log("      startup: first composition ${startup / MICROS_PER_MILLI} ms")
                    settle()
                    for ((n, line) in steps.drop(header.size)) {
                        val t0 = System.currentTimeMillis()
                        try {
                            step(line)
                            log("ok    line $n: $line (${System.currentTimeMillis() - t0} ms)")
                        } catch (t: Throwable) {
                            log("FAIL  line $n: $line: ${t.message?.lineSequence()?.firstOrNull()}")
                            // why: Koin says which class it could not create, and only the innermost cause says why
                            generateSequence(t.cause) { it.cause }.lastOrNull()?.let { log("      cause: ${it.brief()}") }
                            val _ = runCatching { capture("FAILED-line-$n") }
                            throw t
                        }
                    }
                    capture("final")
                    perfSummary()
                }
            }
        } catch (t: Throwable) {
            failure = t
            // why: a coroutine that failed on its own, or the time limit, is thrown once the steps are over, and no line of the journey names it
            log("      thrown: ${t.brief()}")
        } finally {
            recording?.use {
                it.dump(File(out, "journey.jfr").toPath())
                log("      jfr ${File(out, "journey.jfr")}")
            }
            runBlocking { fixture.close() }
            work.deleteRecursively()
        }
        log(if (failure == null) "PASS" else "FAILED")
        failure?.let { throw it }
    }

    private fun Throwable.brief(): String = "${this::class.simpleName}: ${message?.lineSequence()?.firstOrNull()}${stackTrace.firstOrNull { "tyba" in it.className }?.let { " at $it" }.orEmpty()}"

    /**
     * Runs [block] on the Swing event thread, where the App runs: zoomimage, which the comic reader zooms with, refuses any other thread
     * on desktop (docs/reader.md). Coroutines still run, since Main is Unconfined here and the test clock drives the frames.
     */
    private fun onEventThread(block: () -> Unit) {
        var failure: Throwable? = null
        SwingUtilities.invokeAndWait {
            try {
                block()
            } catch (t: Throwable) {
                failure = t
            }
        }
        failure?.let { throw it }
    }

    // why: the system's file picker is out of reach offscreen, so the journey names the file that the next import gets (pick <file>)
    private var picked: Pair<String, ByteArray>? = null

    private val journeyPick: FilePick = { onPicked ->
        {
            val (name, bytes) = checkNotNull(picked) { "an import asked for a file and no pick came before it" }
            onPicked(name) { bytes }
        }
    }

    /**
     * The file [name] of harness/fixtures/imports, kept there as text: a folder is the zip of its files, an .sql file the SQLite database it
     * makes, and mihon.tachibk the backup that the tests of the Mihon import read.
     */
    private fun importFixture(name: String): Pair<String, ByteArray> {
        val fixture = File(fixtures, "imports/$name")
        return when {
            name == "mihon.tachibk" -> name to sampleMihonBackup()

            fixture.isDirectory -> {
                val zip = ByteArrayOutputStream()
                ZipOutputStream(zip).use { out ->
                    fixture.listFiles().orEmpty().sorted().forEach {
                        out.putNextEntry(ZipEntry(it.name))
                        out.write(it.readBytes())
                    }
                }
                "$name.zip" to zip.toByteArray()
            }

            fixture.extension == "sql" -> {
                val db = File(out, ".import.db").apply { delete() }
                BundledSQLiteDriver().open(db.path).use { c -> fixture.readText().split(";\n").filter { it.isNotBlank() }.forEach { c.execSQL(it) } }
                val bytes = db.readBytes()
                db.delete()
                "${fixture.nameWithoutExtension}.db" to bytes
            }

            fixture.isFile -> name to fixture.readBytes()

            else -> error("no fixture $fixture")
        }
    }

    private fun ComposeUiTest.capture(name: String) {
        settle(1000)
        val base = if (name == "final" || name.startsWith("FAILED")) name else "%02d-%s".format(Locale.ROOT, ++shots, name)
        ImageIO.write(onAllNodes(isRoot()).onFirst().captureToImage().toAwtImage(), "png", File(out, "$base.png"))
        File(out, "$base.tree.txt").writeText(onAllNodes(isRoot()).printToString(Int.MAX_VALUE))
        log("      shot $base.png, $base.tree.txt")
    }

    private val timings = linkedMapOf<String, MutableList<Long>>()

    private var startup = 0L

    // why: the UI thread's own CPU time, which other processes on a shared machine (the CI runner) disturb far less than the wall time
    private val threadCpu = ManagementFactory.getThreadMXBean()
    private val cpus = linkedMapOf<String, Long>()

    private val heaps = linkedMapOf<String, String>()

    // why: the first frames after a click hold the switch's own work; the later ones only what the screen draws while idle
    private val heads = linkedMapOf<String, MutableList<Long>>()

    /** Advances [n] frames one at a time and records each frame's wall time (composition, layout and drawing) under [label]. */
    private fun ComposeUiTest.timeFrames(label: String, n: Int) {
        val cpu0 = threadCpu.currentThreadCpuTime
        val us = List(n) {
            val t0 = System.nanoTime()
            mainClock.advanceTimeByFrame()
            waitForIdle()
            (System.nanoTime() - t0) / NANOS_PER_MICRO
        }
        cpus[label] = (cpus[label] ?: 0L) + (threadCpu.currentThreadCpuTime - cpu0) / NANOS_PER_MICRO
        timings.getOrPut(label) { mutableListOf() }.addAll(us)
        heads.getOrPut(label) { mutableListOf() }.add(us.take(HEAD_FRAMES).sum())
        log("      frames $label: total ${us.sum() / MICROS_PER_MILLI} ms, worst ${us.max() / MICROS_PER_MILLI} ms, over 16 ms ${us.count { it > FRAME_BUDGET_US }}")
    }

    /** One line per label: frames, total, worst, the 95th percentile and the frames over the 16 ms budget, also written to perf.txt. */
    private fun perfSummary() {
        if (timings.isEmpty() && heaps.isEmpty()) return
        val lines = listOf("perf  startup: first composition ${startup / MICROS_PER_MILLI} ms") + heaps.map { (label, mb) -> "perf  heap $label: $mb" } + timings.map { (label, us) ->
            val sorted = us.sorted()
            val p95 = sorted[(sorted.size * P95).toInt().coerceAtMost(sorted.lastIndex)]
            val head = heads.getValue(label).sorted().let { it[it.size / 2] }
            "perf  $label: frames ${us.size}, total ${us.sum() / MICROS_PER_MILLI} ms, cpu ${cpus.getValue(label) / MICROS_PER_MILLI} ms, first $HEAD_FRAMES frames (median) ${head / MICROS_PER_MILLI} ms, worst ${sorted.last() / MICROS_PER_MILLI} ms, p95 ${p95 / MICROS_PER_MILLI} ms, over 16 ms ${us.count { it > FRAME_BUDGET_US }}"
        }
        lines.forEach(::log)
        File(out, "perf.txt").writeText(lines.joinToString("\n", postfix = "\n"))
    }

    private val keys = mapOf(
        "Right" to Key.DirectionRight, "Left" to Key.DirectionLeft, "Down" to Key.DirectionDown, "Up" to Key.DirectionUp,
        "PageDown" to Key.PageDown, "PageUp" to Key.PageUp, "Space" to Key.Spacebar, "Home" to Key.MoveHome, "End" to Key.MoveEnd, "Escape" to Key.Escape,
    )

    private fun ComposeUiTest.absent(t: String) {
        settle()
        val n = onAllNodes(hasText(t, substring = true)).fetchSemanticsNodes().size + onAllNodes(hasContentDescription(t, substring = true)).fetchSemanticsNodes().size
        check(n == 0) { "\"$t\" is still on screen ($n nodes)" }
    }

    /** The nodes whose text or description has the rest of [arg], in a node tagged with its first word. */
    private fun within(arg: String): SemanticsMatcher {
        require(' ' in arg) { "a tag and a text, not \"$arg\"" }
        val tag = hasTestTag(arg.substringBefore(' '))
        val text = arg.substringAfter(' ')
        return (hasText(text, substring = true) or hasContentDescription(text, substring = true)) and (tag or hasAnyAncestor(tag))
    }

    private fun ComposeUiTest.step(line: String) {
        val cmd = line.substringBefore(' ')
        val arg = line.substringAfter(' ', "").trim()
        fun need() = arg.ifEmpty { error("$cmd needs an argument") }
        when (cmd) {
            "click" -> click(need())

            "desc" -> clickDesc(need())

            "card" -> card(need())

            // why: tag <testTag> [n] picks the n-th of several same-tagged nodes in tree order (the media link page's member tabs)
            "tag" -> tap(hasTestTag(need().substringBefore(' ')) and hasClickAction(), true, need().substringAfter(' ', "1").toInt() - 1)

            // why: nth <n> <text> picks the n-th of several clickables with the same text (three suggestions' Link buttons)
            // why: more <title part> opens the More menu of that card, when other cards share the screen (desc More takes the first)
            "more" -> tap(hasContentDescription("More") and hasAnyAncestor(hasContentDescription(need(), substring = true) and hasClickAction()), true)

            "nth" -> tap(hasText(need().substringAfter(' ')) and hasClickAction(), false, need().substringBefore(' ').toInt() - 1)

            // why: fill <field label>|<text> types into the field with that label when the form has several (a group's Name above its channel search)
            "fill" -> {
                val label = need().substringBefore('|').trim()
                onAllNodes(hasSetTextAction() and hasText(label)).onFirst().performTextInput(need().substringAfter('|').trim())
                settle()
            }

            // why: a prefilled field (the media link search) is emptied first, as a user selects and deletes its text
            "clear" -> {
                onAllNodes(hasSetTextAction()).onLast().performTextClearance()
                settle()
            }

            "pick" -> picked = importFixture(need())

            "type" -> type(need())

            "submit" -> type(need(), submit = true)

            "settings" -> settings(arg.ifEmpty { null })

            "library" -> library(need())

            "history-stats" -> historyStats()

            "subscriptions" -> openSubscriptions()

            "chip" -> pickChip(need())

            "scroll" -> scrollToText(need())

            "expect" -> expectText(need())

            "expect-card", "expect-desc" -> expectCard(need())

            "absent" -> absent(need())

            // why: a row's size on disk changes with its pages, and other rows share the screen, so these look for a part of a text in one tagged row
            "holds" -> {
                settle()
                waitUntil(timeoutMillis = 5_000) { onAllNodes(within(need())).fetchSemanticsNodes().isNotEmpty() }
            }

            "lacks" -> {
                settle()
                check(onAllNodes(hasTestTag(need().substringBefore(' '))).fetchSemanticsNodes().isNotEmpty()) { "no ${arg.substringBefore(' ')} on screen" }
                check(onAllNodes(within(arg)).fetchSemanticsNodes().isEmpty()) { "\"${arg.substringAfter(' ')}\" is in ${arg.substringBefore(' ')}" }
            }

            "ctrl-k" -> {
                onAllNodes(isRoot()).onFirst().performKeyInput {
                    keyDown(Key.CtrlLeft)
                    pressKey(Key.K)
                    keyUp(Key.CtrlLeft)
                }
                settle()
            }

            // why: dragging has no journey command, so a reorderable row's Move up and Move down actions stand in for it: custom <testTag> <label part>
            "custom" -> {
                val tag = need().substringBefore(' ')
                val label = need().substringAfter(' ')
                settle()
                // why: a node outside any list (the reader's player toolbar) has nothing to scroll, so only a node in a scrolling list scrolls into view first
                val node = onNode(hasTestTag(tag))
                val actions = runCatching { node.performScrollTo() }.getOrElse { node }.fetchSemanticsNode().config[SemanticsActions.CustomActions]
                val action = actions.firstOrNull { it.label.contains(label) } ?: error("no action containing \"$label\" on $tag: ${actions.map { it.label }}")
                runOnUiThread { action.action() }
                settle()
            }

            // why: a journey cannot drag; slide <testTag> <value> sets a slider through its accessibility action, as a screen reader or the arrow keys would
            "slide" -> {
                val tag = need().substringBefore(' ')
                val value = need().substringAfter(' ').toFloat()
                settle()
                onNode(hasTestTag(tag)).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { val _ = it(value) }
                settle()
            }

            // why: the player hides its controls while playing; moving the mouse over the window brings them back, as it does for a user
            // why: the reader's bars toggle on a tap in the middle of the page, which has no click action to find by tag
            "middle" -> {
                onAllNodes(isRoot()).onFirst().performMouseInput { mouseClick(center) }
                settle()
            }

            "hover" -> {
                onAllNodes(isRoot()).onFirst().performMouseInput {
                    moveTo(center)
                    moveBy(Offset(5f, 5f))
                }
                settle()
            }

            // why: the reader turns pages with the keyboard: key <name>, one of the names in [keys]
            "key" -> {
                val k = keys[need()] ?: error("key must be one of ${keys.keys}")
                onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(k) }
                settle()
            }

            "wait" -> settle(need().toLong())

            // why: frames <label> <text>: clicks the tab or button with that text and times each frame after it, so a tab switch's cost shows per frame (#433)
            "frames", "frames-card" -> {
                val target = if (cmd == "frames") hasText(need().substringAfter(' ')) and hasClickAction() else hasContentDescription(need().substringAfter(' '), substring = true) and hasClickAction()
                settle()
                waitUntil(timeoutMillis = 5_000) { onAllNodes(target).fetchSemanticsNodes().isNotEmpty() }
                mainClock.autoAdvance = false
                onAllNodes(target).onFirst().performClick()
                timeFrames(need().substringBefore(' '), SWITCH_FRAMES)
                mainClock.autoAdvance = true
                settle()
            }

            // why: fling <label> <n>: scrolls the largest list n times by most of its height and times each frame, as a user flicking through it (#434);
            // a negative n scrolls back up, so a second pass over the same rows times the warm list instead of its idle end
            "fling" -> {
                settle()
                val lists = onAllNodes(hasScrollAction())
                val nodes = lists.fetchSemanticsNodes()
                val biggest = nodes.indices.maxBy { nodes[it].boundsInRoot.height * nodes[it].boundsInRoot.width }
                val n = need().substringAfter(' ').toInt()
                val step = nodes[biggest].boundsInRoot.height * FLING_SHARE * n.sign
                mainClock.autoAdvance = false
                repeat(abs(n)) {
                    lists[biggest].performSemanticsAction(SemanticsActions.ScrollBy) { val _ = it(0f, step) }
                    timeFrames(need().substringBefore(' '), FLING_FRAMES)
                }
                mainClock.autoAdvance = true
                settle()
            }

            // why: turns <label> <key> <n>: presses the key n times and times each page turn's frames, as a reader paging through a chapter
            "turns" -> {
                val (label, keyName, n) = need().split(' ').also { require(it.size == 3) { "turns needs <label> <key> <n>" } }
                val k = keys[keyName] ?: error("key must be one of ${keys.keys}")
                settle()
                mainClock.autoAdvance = false
                repeat(n.toInt()) {
                    onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(k) }
                    timeFrames(label, TURN_FRAMES)
                }
                mainClock.autoAdvance = true
                settle()
            }

            // why: heap <label>: the heap in use after a full collection, so what a screen keeps alive shows apart from its garbage, and the
            // process's resident memory, since Skia keeps decoded images outside the heap
            "heap" -> {
                settle()
                val rt = Runtime.getRuntime()
                repeat(2) { System.gc() }
                val heap = (rt.totalMemory() - rt.freeMemory()) / BYTES_PER_MB
                val rssKb = File("/proc/self/status").readLines().firstOrNull { it.startsWith("VmRSS:") }?.filter(Char::isDigit)?.toLongOrNull()
                // why: the app's image loader is the process-wide singleton; its memory cache holds every decoded thumbnail and page
                val images = SingletonImageLoader.get(PlatformContext.INSTANCE).memoryCache
                val line = "$heap MB, resident ${rssKb?.let { it * KB / BYTES_PER_MB } ?: "?"} MB, image cache ${images?.size?.div(BYTES_PER_MB) ?: 0} MB in ${images?.keys?.size ?: 0} images"
                heaps[need()] = line
                log("      heap ${need()}: $line")
            }

            "shot" -> capture(need())

            else -> error("unknown command \"$cmd\"")
        }
    }
}
