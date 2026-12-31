package io.gitlab.marcosfariasdev.tyba.desktop.shots

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.desktop.TestApp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MemoryBackupFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveCardPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.AutoCategoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.VideoCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.testing.AppFixture
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.Scenario
import io.gitlab.marcosfariasdev.tyba.testing.Showcase
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.Thumbs
import io.gitlab.marcosfariasdev.tyba.testing.plus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test

/** Renders every screen to build/shots/<size>/<name>.png. Run with `./gradlew :app:desktopApp:shots [-Pshots=<glob>]` (excluded from `check`). One subclass per size so Gradle runs them in parallel forks. */
class PhoneShots : UiShots("phone", 411, 891, 2f)
class TabletShots : UiShots("tablet", 840, 1100, 1f)
class DesktopShots : UiShots("desktop", 1440, 900, 1f)

/** One render: the app's graph, the player shown over it and the platform's engine. */
internal class Env(val fixture: AppFixture, val ui: PlayerUi, val platform: ShotsPlatform) {
    val graph: TestGraph get() = fixture.graph
    fun seed(vararg s: Scenario) = runBlocking { fixture.seed(*s) }
}

@OptIn(ExperimentalTestApi::class)
private typealias Steps = ComposeUiTest.(Env) -> Unit

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
abstract class UiShots(private val sizeName: String, private val w: Int, private val h: Int, private val density: Float) {
    private val threads = TestThreads()
    private val out = File(System.getProperty("shots.dir") ?: "build/shots")

    // why: one fork per size, so each owns its thumbnails dir and seed DB (no write races); thumbnails sit under the library cache folder, the only local place the image loader reads
    private val work = Files.createTempDirectory("shots-$sizeName").toFile()
    private val thumbs = Thumbs(File(work, "thumbs"))
    private val only = System.getProperty("shots.only")?.let { g -> Regex(g.split('*').joinToString(".*") { Regex.escape(it) }) }
    private val fixtures = File(checkNotNull(System.getProperty("fixtures.dir")) { "fixtures.dir is not set: run the shots through the :app:desktopApp:shots task" })

    // why: seeding is slow; seed one file DB once and give every render its own copy (steps mutate the DB)
    private val seedDb: File by lazy {
        File(work, "seed.db").also { f ->
            val db = Room.databaseBuilder<TybaDatabase>(f.path).setDriver(BundledSQLiteDriver()).setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build()
            val seeding = AppFixture(db, newGraph = { d, clock -> TestGraph(d, clock = clock) })
            runBlocking {
                seeding.seed(Showcase(thumbs).all(fixtures) + Showcase.stableLook)
                seeding.close()
            }
        }
    }

    // why: never closed, so the chat session stays connected and does not reconnect during a shot
    private val scriptedChat = ChatConnector {
        val lines = File(fixtures, "fake-channel/chat-frames.txt").readLines().filter { it.isNotBlank() }
        val ch = Channel<String>(Channel.UNLIMITED).also { c -> lines.forEach { c.trySend(it) } }
        object : ChatConnection {
            override val frames: ReceiveChannel<String> = ch
            override suspend fun send(frame: String) {}
            override suspend fun close() {}
        }
    }

    @AfterTest fun closeThreads() = threads.close()

    private fun env(seed: Boolean): Env {
        val db = if (seed) Room.databaseBuilder<TybaDatabase>(seedDb.copyTo(File.createTempFile("render", ".db", work), overwrite = true).path).setDriver(BundledSQLiteDriver()).build() else testDatabase()
        val platform = ShotsPlatform()
        val fixture = AppFixture(
            db,
            platform.engine,
            FakeDownloadHost(listOf(DownloadLocation("/home/user/.local/share/tyba/downloads"), DownloadLocation("/home/user/Videos/tyba"))),
            threads.scope(),
            newGraph = { d, clock -> TestGraph(d, scope = threads.scope(), clock = clock, chatConnector = scriptedChat, cacheDir = work.toOkioPath()) },
        )
        // why: App runs start-up once per library; its feed refresh has no network and would pop a "feeds failed" snackbar into every shot
        fixture.graph.startup.start(CoroutineScope(Job().apply { cancel() }), backupFolder = MemoryBackupFolder())
        return Env(fixture, PlayerUi(fixture.graph.watchTogether, fixture.controller, platform, fixture.downloads), platform)
    }

    /**
     * Waits until the frame stops changing: DB flows and Coil thumbnails land on IO threads, so no sleep length is right.
     * Bounded: an endless animation (indeterminate progress bar) never goes still, and the shot is taken anyway.
     */
    private fun ComposeUiTest.quiet() {
        settle(1000) // finish transitions and enter animations first, so only IO results can still change the frame
        var last = 0
        var same = 0
        val end = System.nanoTime() + 1_500_000_000L
        while (same < 4 && System.nanoTime() < end) {
            Thread.sleep(50)
            settle(16)
            val img = onAllNodes(isRoot()).onFirst().captureToImage().toAwtImage()
            val sig = img.getRGB(0, 0, img.width, img.height, null, 0, img.width).contentHashCode()
            if (sig == last) {
                same++
            } else {
                same = 0
                last = sig
            }
        }
        settle(500) // crossfade of the last thumbnails
    }

    /** Wall-clock wait: the hover dwell reads the real clock, which virtual time does not move. */
    private fun ComposeUiTest.realWait(ms: Long) {
        var left = ms
        while (left > 0) {
            Thread.sleep(100)
            settle(100)
            left -= 100
        }
    }

    private val failures = mutableListOf<String>()

    private fun shot(name: String, seed: Boolean = true, steps: Steps = {}) {
        if (only?.matches(name) == false) return
        val e = env(seed)
        try {
            runDesktopComposeUiTest((w * density).toInt(), (h * density).toInt()) {
                val owner = object : LifecycleOwner {
                    val reg = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
                    override val lifecycle: Lifecycle get() = reg
                }
                setContent { CompositionLocalProvider(LocalDensity provides Density(this@UiShots.density), LocalLifecycleOwner provides owner) { TestApp(e.graph, e.ui, desktop = if (sizeName == "desktop") DesktopUi() else null) } }
                settle()
                fun capture(file: String) = ImageIO.write(onAllNodes(isRoot()).onFirst().captureToImage().toAwtImage(), "png", File(out, "$sizeName/$file.png").apply { parentFile.mkdirs() })
                try {
                    steps(e)
                } catch (t: Throwable) {
                    val _ = runCatching { capture("FAILED-$name") }
                    throw t
                }
                quiet()
                capture(name)
            }
        } catch (t: Throwable) {
            failures += "$sizeName/$name: ${t.message?.take(300)}"
        }
        runBlocking { e.fixture.close() }
    }

    private fun item(s: String, id: String) = PlayItem(s, id, ContentType.VIDEO, "Playing now: a fairly long title that should wrap", "https://x/$id", "c1", "Linus Tech Notes", thumbs.thumb(3))
    private fun fcItem(id: String, title: String = "Item $id", type: ContentType = ContentType.VIDEO, entry: EntryRef? = null) = PlayItem("fake-channel", id, type, title, "https://fake-channel.example.com/watch/$id", "fc-full", "Fake Channel", entry = entry)

    private fun density(d: FeedDensity, screen: LayoutScreen = LayoutScreen.FEED): Steps = { e ->
        runBlocking { e.graph.prefs.set(screen.pref, d) }
        settle()
    }
    private fun prefs(vararg s: Scenario): Steps = { e ->
        e.seed(*s)
        settle()
    }
    private fun <T> setting(p: Pref<T>, v: T) = Scenario { it.graph.prefs.set(p, v) }
    private val byChannel = setting(AutoCategoryPref, true) + setting(VideoCategoriesPref, false)

    /** A media link of Retro Bytes and Fake Channel, named after Retro Bytes (ADR 0006). */
    private fun linkTwo(e: Env) = runBlocking {
        val subs = e.graph.subscriptions.all().first()
        e.graph.mediaLinkRepository.newMediaLink(subs.first { it.name == "Retro Bytes" }.asMember(), subs.first { it.name == "Fake Channel" }.asMember())
    }
    private val audioOnly = setting(AudioOnlyPref, true)

    // why: the language Pref is internal to :app:sharedUI
    private fun language(tag: String) = Scenario { it.db.settings().put(Setting("device.language", tag)) }

    @Test
    fun all() {
        // why: the test thread is not the Swing EDT, and navigation's lifecycle insists on the main thread; an unconfined Main makes any thread count
        Dispatchers.setMain(UnconfinedTestDispatcher())
        shot("feed-auto")
        listOf(
            "feed-1" to FeedDensity(columns = 1),
            "feed-2" to FeedDensity(columns = 2),
            "feed-3" to FeedDensity(columns = 3),
            "feed-4" to FeedDensity(columns = 4),
            "feed-list" to FeedDensity.LIST,
        ).forEach { (name, d) -> shot(name, steps = density(d)) }
        shot("layout-dialog") { e ->
            density(FeedDensity(list = true, columns = 2))(this, e)
            clickDesc("View")
        }
        shot("feed-archive-card", steps = prefs(setting(ArchiveCardPref, false)))
        shot("feed-item-menu") { clickDesc("More") }
        shot("feed-source-menu") {
            onNodeWithTag("feed-filter-action").performClick()
            onNodeWithTag("feed-filter-source-fake-tube").performScrollTo().performClick()
        }
        shot("feed-overflow") { clickDesc("More options") }
        if (sizeName == "tablet") shot("rail-layout", steps = prefs(setting(UiLayoutPref, UiLayout.TABLET)))
        if (sizeName == "desktop") {
            shot("feed-hover-card") {
                val card = onAllNodes(hasContentDescription("Episode 112", substring = true) and hasClickAction()).onFirst()
                card.performMouseInput {
                    moveTo(center)
                    moveBy(Offset(3f, 3f))
                    moveBy(Offset(-2f, 1f))
                }
                mainClock.autoAdvance = false
                realWait(1600)
            }
        }
        shot("feed-list-item-menu") { e ->
            density(FeedDensity.LIST)(this, e)
            clickDesc("More")
        }
        shot("feed-type-filter") {
            onNodeWithTag("feed-filter-action").performClick()
            onNodeWithTag("feed-filter-type-PODCAST").performScrollTo().performClick()
        }
        shot("feed-group") { click("Retro") }
        shot("feed-category") {
            onNodeWithTag("feed-filter-action").performClick()
            onNodeWithTag("feed-filter-category-Gaming").performScrollTo().performClick()
        }
        shot("feed-category-more") {
            onNodeWithTag("feed-filter-action").performClick()
            onNodeWithTag("feed-filter-category-Gaming").performScrollTo()
        }
        shot("subscriptions-category") {
            openSubscriptions()
            pickChip("Gaming")
        }
        shot("subscriptions-by-channel") { e ->
            e.seed(byChannel)
            openSubscriptions()
        }
        shot("settings-data-category-mode") {
            settings("Feed & library")
            click("Categorize automatically")
        }
        shot("subscriptions") { openSubscriptions() }
        shot("subscriptions-group") {
            openSubscriptions()
            click("Retro")
        }
        shot("subscriptions-channel-menu") {
            openSubscriptions()
            click("Retro Bytes")
        }
        shot("groups") { openGroups() }
        shot("media-link") { e ->
            linkTwo(e)
            openSubscriptions()
            click("Retro Bytes")
        }
        shot("media-link-edit") { e ->
            linkTwo(e)
            openSubscriptions()
            click("Retro Bytes")
            click("Edit members")
        }
        shot("media-link-picker") {
            channel()
            clickDesc("More options")
            click("Add to media link…")
        }
        shot("groups-categories") { e ->
            prefs(byChannel)(this, e)
            openGroups()
        }
        shot("groups-category-channels") { e ->
            prefs(byChannel)(this, e)
            openGroups()
            onAllNodes(hasScrollAction()).onLast().performScrollToNode(hasText("Music"))
            click("Music")
        }
        shot("groups-item-menu") {
            openGroups()
            clickDesc("More")
        }
        shot("group-editor") {
            openGroups()
            click("Retro")
        }
        shot("group-editor-new") {
            openGroups()
            onNodeWithTag("create-fab").performClick()
        }
        shot("group-editor-discard") {
            openGroups()
            click("Retro")
            type("New ")
            clickDesc("Back")
        }
        shot("library-queue") { library("Queue") }
        shot("library-queue-playing") { e ->
            library("Queue")
            e.ui.controller.open(item("rss", "p1"))
        }
        shot("library-history") { library("History") }
        shot("library-history-list") { e ->
            density(FeedDensity.LIST, LayoutScreen.HISTORY)(this, e)
            library("History")
        }
        // why: the bar's field opens the search view, whose own field takes the text
        shot("library-history-search") {
            library("History")
            onAllNodes(hasSetTextAction()).onLast().performClick()
            settle()
            type("build")
        }
        shot("library-history-item-menu") {
            library("History")
            clickDesc("More")
        }
        shot("library-history-stats") {
            historyStats()
        }
        shot("library-history-stats-month") {
            historyStats()
            click("30 days")
        }
        shot("library-history-stats-year") {
            historyStats()
            click("1 year")
        }
        shot("library-bookmarks") {
            library("Bookmarks")
            expectCard("Retro Bytes")
        }
        shot("library-bookmarks-all") {
            library("Bookmarks")
            click("All")
            expectText("Best explanation of the idea")
        }
        shot("library-bookmarks-channel") {
            library("Bookmarks")
            card("Retro Bytes")
            expectText("Play all")
        }
        shot("library-bookmarks-item") {
            library("Bookmarks")
            card("Retro Bytes")
            click("Episode 112: the cost of abstractions")
            expectText("Go to channel")
        }
        shot("library-downloads") { library("Downloads") }
        shot("library-downloads-grid") { e ->
            density(FeedDensity.AUTO, LayoutScreen.DOWNLOADS)(this, e)
            library("Downloads")
        }
        shot("library-downloads-item-menu") {
            library("Downloads")
            clickDesc("More")
        }
        shot("library-downloads-series") {
            library("Downloads")
            click("Fixture Comic")
            expectText("Chapter 10.5")
        }
        shot("library-downloads-in-progress") {
            library("Downloads")
            click("In progress · 7")
        }
        shot("series-comic-volumes") {
            browseSection("Fake Channel", "Comics")
            card("Fixture Comic")
            expectText("Volume 2")
        }
        shot("series-cover-viewer") {
            browseSection("Fake Channel", "Comics")
            card("Fixture Comic")
            onNodeWithTag("detail-cover").performClick()
            settle()
            expectText("Change cover…")
        }
        shot("series-download-chapters") {
            browseSection("Fake Channel", "Comics")
            card("Fixture Comic")
            // why: a header with room for two buttons only keeps Download in its menu
            if (onAllNodes(hasText("Download…")).fetchSemanticsNodes().isEmpty()) clickDesc("More options")
            click("Download…")
            expectText("Download chapters")
        }
        // docs/library.md: a type's home (pinned shelves beside the list of sources), another type, a source's page, a section's page and Manage shelves
        shot("browse") { click("Browse") }
        shot("browse-type-comics") {
            click("Browse")
            // why: a phone picks the type in the menu of a chip
            if (sizeName == "phone") onNode(hasTestTag("browse-type-chip")).performClick()
            click("Comics")
        }
        shot("browse-source-page") {
            click("Browse")
            click("Fake Channel")
        }
        shot("browse-section-page") {
            click("Browse")
            click("See all")
        }
        shot("browse-manage-shelves") {
            click("Browse")
            clickDesc("More options")
            click("Manage shelves")
            expectText("Done")
        }
        shot("browse-pin-from-section") {
            click("Browse")
            click("See all")
            clickDesc("Unpin shelf")
            clickDesc("Pin shelf")
        }
        // the fake-channel series card (kind "series") and season 2's episodes
        shot("browse-section-episodes") {
            browseSection("Fake Channel", "Latest episodes")
            expectCard("Fixture Show")
        }
        shot("series") {
            browseSection("Fake Channel", "Latest episodes")
            card("Fixture Show")
            expectText("Season 2")
        }
        shot("series-season-2") {
            browseSection("Fake Channel", "Latest episodes")
            card("Fixture Show")
            click("Season 2")
            expectCard("Episode 3")
        }
        // why: on desktop the header's search field comes first in the tree; it submits into Browse
        if (sizeName == "desktop") {
            shot("browse-header-search") {
                onAllNodes(hasSetTextAction()).onFirst().apply {
                    performTextInput("rust compiler internals")
                    performImeAction()
                }
                settle()
            }
        }
        shot("browse-query") {
            click("Browse")
            type("rust compiler internals")
        }
        shot("settings") { settings() }
        shot("settings-playback") { settings("Playback") }
        shot("settings-playback-choice") {
            settings("Playback")
            click("Default quality")
        }
        if (sizeName == "phone") {
            shot("settings-playback-captions") {
                settings("Playback")
                onAllNodes(hasText("Preferred language") and hasClickAction()).onLast().performScrollTo().performClick()
                settle()
            }
        }
        shot("settings-integrations") { settings("Integrations & trackers") }
        shot("settings-integrations-on") { e ->
            e.seed(setting(IntegrationSwitch.SPONSORBLOCK.pref, true), setting(IntegrationSwitch.DEARROW.pref, true))
            settings("Integrations & trackers", page = "SponsorBlock")
        }
        shot("settings-integrations-colour") {
            settings("Integrations & trackers", page = "SponsorBlock")
            clickDesc("Colour of Sponsor")
        }
        shot("settings-downloads") { settings("Downloads & storage") }
        shot("settings-extensions") { settings("Sources & extensions") }
        if (sizeName != "phone") {
            shot("settings-integrations-dearrow") { settings("Integrations & trackers", page = "DeArrow") }
            shot("settings-downloads-location") {
                settings("Downloads & storage")
                scrollToText("Location")
            }
            shot("settings-extensions-installed") { settings("Sources & extensions", page = "Installed") }
        }
        shot("settings-data") { settings("Devices, sync & backup", page = "Backup") }
        shot("settings-devices") { settings("Devices, sync & backup") }
        shot("settings-devices-on") { e ->
            prefs(setting(io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref, true))(this, e)
            settings("Devices, sync & backup")
        }
        shot("settings-devices-pair") { e ->
            prefs(setting(io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref, true))(this, e)
            settings("Devices, sync & backup")
            click("Pair a device")
            expectText("Or its address or pairing link")
        }
        val pairedPhone = Scenario { f ->
            val now = System.currentTimeMillis()
            f.db.sync().putDevice(io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice("pixel", "Pixel 8", "cert", now - 41L * 86_400_000))
            f.db.sync().putPeer(io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer("pixel", address = "100.101.7.3", lastAddress = "192.168.1.42:47110", lastSeenAtMillis = now - 120_000))
            f.db.settings().put(Setting("device.sync.seen", """{"pixel":${now - 3_600_000}}"""))
            f.db.settings().put(
                Setting(
                    "device.sync.details",
                    """{"pixel":{"app":"0.14.2","platform":"Android 16 · Google Pixel 8","protocol":3,"connectedAtMillis":${now - 3_600_000},""" +
                        """"sent":14,"received":231,"takes":["SETTINGS","SUBSCRIPTIONS","PLAYLISTS","HISTORY","QUEUE","FEED"],"handoff":true,"relays":true}}""",
                ),
            )
        }
        shot("settings-devices-paired") { e ->
            e.seed(setting(io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref, true), pairedPhone)
            settings("Devices, sync & backup")
        }
        shot("settings-devices-page") { e ->
            e.seed(setting(io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref, true), pairedPhone)
            settings("Devices, sync & backup")
            click("Pixel 8")
        }
        shot("settings-devices-help") { e ->
            e.seed(setting(io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref, true))
            settings("Devices, sync & backup")
            clickDesc("Help: What this device syncs")
        }
        if (sizeName != "desktop") {
            shot("feed-frequency-help") {
                onNodeWithTag("feed-filter-action").performClick()
                onNodeWithTag("feed-filter-frequency-RARELY").performScrollTo()
                clickDesc("Help: Frequency")
            }
        }
        shot("settings-devices-firewall") {
            settings("Devices, sync & backup")
            click("Devices can't find each other?")
            expectText("Other devices reach this one on:")
        }
        if (sizeName == "desktop") {
            shot("settings-shortcuts") {
                settings("Appearance & accessibility", page = "Keyboard shortcuts")
                expectText("Reset all shortcuts")
            }
            shot("settings-shortcuts-recording") {
                settings("Appearance & accessibility", page = "Keyboard shortcuts")
                onNodeWithTag("key-add-ToggleMute").performScrollTo().performClick()
                settle()
                expectText("Press keys…")
            }
            shot("settings-shortcuts-conflict") {
                settings("Appearance & accessibility", page = "Keyboard shortcuts")
                onNodeWithTag("key-add-GoFeed").performScrollTo().performClick()
                settle()
                onNodeWithTag("key-recorder").performKeyInput {
                    keyDown(Key.CtrlLeft)
                    pressKey(Key.Q)
                    keyUp(Key.CtrlLeft)
                }
                settle()
                expectText("Replace")
            }
        }
        shot("settings-about") { settings("About & diagnostics") }
        shot("settings-about-changelog") {
            settings("About & diagnostics")
            click("What's new")
        }
        shot("settings-about-libraries") {
            settings("About & diagnostics")
            click("Open source projects")
        }
        shot("mini-player") { e -> e.ui.controller.open(item("rss", "p1")) }
        shot("player") { e -> e.ui.open(item("rss", "p1")) }
        shot("mini-player-audio-only") { e ->
            e.seed(audioOnly)
            e.ui.controller.open(item("rss", "p1"))
        }
        val musicPlayer: Steps = { e ->
            e.seed(Showcase.musicQueue(thumbs))
            e.ui.open(PlayItem("fake-channel", "up1", ContentType.MUSIC, "Slow Tide", "https://fake-channel.example.com/watch/up1", "fc-full", "Neon Harbor", thumbs.square(1), 214))
        }
        shot("music-player", steps = musicPlayer)
        shot("music-player-queue") { e ->
            musicPlayer(e)
            if (sizeName == "phone") click("NEXT")
        }
        shot("player-audio-only") { e ->
            e.seed(audioOnly)
            e.ui.open(item("rss", "p1"))
        }
        // the queue panel is always part of the expanded player (below the video, or a side panel when wide)
        shot("player-queue") { e -> e.ui.open(item("rss", "p1")) }
        listOf<Pair<String, Steps>>(
            "empty-feed" to {},
            "empty-subscriptions" to { openSubscriptions() },
            "empty-groups" to { openGroups() },
            "empty-queue" to { library("Queue") },
            "empty-history" to { library("History") },
            "empty-downloads" to { library("Downloads") },
            "empty-browse" to { click("Browse") },
            "empty-settings-extensions" to { settings("Sources & extensions") },
        ).forEach { (name, steps) -> shot(name, seed = false, steps = steps) }
        shot("channel") { channel() }
        listOf("Shorts", "Live", "Playlists", "Community").forEach { tab -> shot("channel-${tab.lowercase()}") { channel(tab) } }
        shot("channel-community-more") {
            channel("Community")
            onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Load more"))
            click("Load more")
        }
        shot("remote-playlist") {
            channel("Playlists")
            card("Starters")
        }
        shot("channel-subscribe-dialog") {
            search()
            clickDesc("More")
            click("Follow Shorts Only")
        }
        shot("channel-single-tab") {
            search()
            click("Shorts Only")
        }
        // the search of a type's home groups its results by source; See all opens one source's results; a source page searches only that source
        shot("browse-results-by-source") { search() }
        shot("browse-source-search") {
            click("Browse")
            click("Fake Channel")
            type("cats", submit = true)
        }
        shot("browse-see-all") {
            search()
            click("See all 4")
        }
        shot("browse-back-from-channel") {
            search()
            click("Shorts Only")
            clickDesc("Back")
            expectCard("cats 1")
        }
        shot("browse-back-from-video") { e ->
            search()
            card("cats 1")
            e.ui.expanded = false
            settle()
            expectCard("cats 1")
        }
        shot("browse-back-from-playlist") {
            click("Browse")
            type("Fake")
            // why: Enter goes to the source the text names, so the search is the "Search in" row, over the list's own
            onAllNodes(hasText("All sources")).onLast().performClick()
            settle()
            // why: the list of sources beside the results names it too
            tap(hasText("Fake Channel") and hasClickAction(), false, if (sizeName == "phone") 0 else onAllNodes(hasTestTag("browse-sources")).fetchSemanticsNodes().size)
            click("Playlists")
            card("Starters")
            clickDesc("Back")
            clickDesc("Back")
            expectCard("Fake 1")
        }
        val fcPlayer: Steps = { e -> e.ui.open(fcItem("up1", "Upload 1")) }
        shot("player-tabs") { e ->
            fcPlayer(e)
            expectText("Queue")
            expectText("Up next")
            expectText("Chapters")
        }
        shot("player-chat") { e ->
            e.ui.open(fcItem("lv0", "Live now", ContentType.LIVE))
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("hello chat", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            expectText("Chat")
        }
        fun ComposeUiTest.fcOpen(e: Env, id: String, mode: CommentsMode? = null, positionMillis: Long? = null, type: ContentType = ContentType.VIDEO) {
            mode?.let { e.seed(setting(CommentsModePref, it)) }
            positionMillis?.let { e.platform.position = it }
            e.ui.open(fcItem(id, type = type))
        }

        // why: the overlay's frame loop never lets waitForIdle return while the clock auto-advances, so these shots step virtual time by hand
        fun ComposeUiTest.drift() {
            mainClock.autoAdvance = false
            settle(3000)
        }
        shot("player-parts") { e ->
            fcOpen(e, "pt1")
            expectText("Parts")
        }
        shot("player-episodes") { e ->
            fcOpen(e, "ep1")
            expectText("Episodes")
        }
        shot("player-series-episode") { e ->
            e.ui.open(fcItem("sr1-s2e2", "Episode 2", entry = EntryRef("sr1", "Fixture Show", "s2", 2, 2.0)))
            expectText("Fixture Show · S2 E2")
            if (sizeName != "phone") {
                click("Episodes")
                expectText("2. Episode 2")
            }
        }
        // why: from here on the player sits at 2:00, where the comments and chat overlays have something to show
        val atTwo = 120_000L
        shot("player-comments-panel") { e ->
            fcOpen(e, "up1", CommentsMode.PANEL, atTwo)
            expectText("Comments")
        }
        shot("player-comments-overlay") { e ->
            fcOpen(e, "up1", CommentsMode.OVERLAY, atTwo)
            drift()
        }
        shot("player-chat-overlay") { e ->
            fcOpen(e, "lv0", CommentsMode.OVERLAY, atTwo, type = ContentType.LIVE)
            drift()
        }
        val fcPlayerAtTwo: Steps = { e ->
            e.platform.position = atTwo
            fcPlayer(e)
        }
        shot("player-no-chat") { e ->
            fcPlayerAtTwo(e)
            expectText("Up next")
            check(onAllNodes(hasText("Chat")).fetchSemanticsNodes().isEmpty()) { "Chat tab on a VOD" }
        }
        shot("player-tabs-up-next") { e ->
            fcPlayerAtTwo(e)
            click("Up next")
            expectCard("Related video 1")
        }
        shot("player-tabs-chapters") { e ->
            fcPlayerAtTwo(e)
            click("Chapters")
            expectText("Main part")
        }
        shot("player-tabs-empty-queue") { e ->
            runBlocking { e.graph.queueRepository.clearQueue() }
            fcPlayerAtTwo(e)
            click("Up next")
            expectCard("Related video 1")
        }
        shot("player-like-toggle") { e ->
            fcPlayerAtTwo(e)
            click("Like")
            expectText("Liked")
        }
        shot("player-disliked") { e ->
            runBlocking { e.graph.playlistRepository.toggleBuiltin(BuiltinPlaylist.DISLIKED, item("rss", "p1")) }
            e.platform.position = atTwo
            e.ui.open(item("rss", "p1"))
            expectCard("Disliked")
        }
        shot("player-save-picker") { e ->
            fcPlayerAtTwo(e)
            onAllNodes(hasContentDescription("Save") and hasClickAction()).onFirst().performScrollTo().performClick()
            expectText("New playlist")
        }
        shot("library-playlists") {
            library("Playlists")
            expectCard("Disliked")
        }
        shot("library-playlist-open") {
            library("Playlists")
            playlist("Retro computing")
            expectText("Shuffle")
        }
        shot("library-playlist-synced") {
            library("Playlists")
            playlist("Synced starters")
            expectText("Sync now")
        }
        shot("library-playlist-import") {
            library("Playlists")
            onNodeWithTag("create-fab").performClick()
            click("Add from link")
            expectText("Add a playlist from a link")
        }
        shot("settings-integrations-ryd") { e ->
            e.seed(setting(IntegrationSwitch.RYD.pref, true))
            settings("Integrations & trackers", page = "Return YouTube Dislike")
            expectText("Show dislike counts")
        }
        shot("settings-extension-page") {
            settings("Sources & extensions", page = "Installed")
            click("Fake Channel")
            expectText("Addresses it may reach")
        }
        shot("settings-extension-instances") {
            settings("Sources & extensions", page = "Installed")
            click("Fake Live")
            expectText("mirror-one.example.net")
        }
        shot("settings-extensions-no-instances-section") {
            settings("Sources & extensions", page = "Installed")
            check(onAllNodes(hasText("Addresses it may reach")).fetchSemanticsNodes().isEmpty()) { "Addresses section still on the list" }
        }
        shot("settings-language") { settings("Content & languages") }
        if (sizeName != "phone") {
            shot("settings-extensions-manual") {
                settings("Sources & extensions", page = "Add extension")
                scrollToText("Install manually")
            }
        }
        shot("feed-pt-br", steps = prefs(language("pt-BR")))
        shot("feed-zh", steps = prefs(language("zh-CN")))
        shot("settings-extensions-pt-br") { e ->
            prefs(language("pt-BR"))(this, e)
            settings("Fontes e extensões", label = "Configurações", page = "Adicionar extensão")
            expectText("Instalar manualmente")
        }
        shot("settings-language-switch") {
            settings("Appearance & accessibility")
            click("System default")
            onNodeWithTag("language-zh-cn").performScrollTo().performClick()
            settle()
            expectText("应用语言")
        }
        shot("feed-members-only", steps = density(FeedDensity(columns = 2)))
        shot("player-error-bot") { e ->
            e.ui.open(fcItem("bot1", "Bot check"))
            expectText("Blocked by a bot check")
        }
        shot("player-error-bot-details") { e ->
            e.ui.open(fcItem("bot1", "Bot check"))
            onAllNodes(hasText("Details") or hasContentDescription("Details")).onFirst().performClick()
            settle()
        }
        shot("player-members-only") { e ->
            e.platform.position = atTwo
            e.ui.open(PlayItem("fake-channel", "up2", ContentType.VIDEO, "Upload 2", "https://fake-channel.example.com/watch/up2", "fc-full", "Fake Channel", thumbs.thumb(2), 422, membersOnly = true))
        }
        if (sizeName == "desktop") {
            shot("player-comments-below") { e ->
                fcOpen(e, "up1", CommentsMode.PANEL, atTwo)
                waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Comments"), useUnmergedTree = true).fetchSemanticsNodes().any { it.boundsInRoot.top > 400 } }
                val tab = onAllNodes(hasText("Comments"), useUnmergedTree = true).fetchSemanticsNodes().first { it.boundsInRoot.top > 400 }.boundsInRoot.center
                onAllNodes(isRoot()).onFirst().performMouseInput { click(tab) }
                settle()
                expectText("Most liked")
                click("2 replies")
                settle()
                onNodeWithText("Same here lol", substring = true).performScrollTo()
                settle()
            }
        }
        if (sizeName == "desktop") {
            shot("player-seek-dots") { e ->
                fcOpen(e, "up1", CommentsMode.PANEL, atTwo)
                waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Comments"), useUnmergedTree = true).fetchSemanticsNodes().any { it.boundsInRoot.top > 400 } }
                settle(1000)
                onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(500f, 300f)) }
                settle(300)
                onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(117f, 533f)) }
                settle(400)
            }
        }
        if (sizeName == "desktop") {
            shot("player-comment-chapters") { e ->
                fcOpen(e, "up1", CommentsMode.PANEL, atTwo)
                waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Comments"), useUnmergedTree = true).fetchSemanticsNodes().any { it.boundsInRoot.top > 400 } }
                val tab = onAllNodes(hasText("Comments"), useUnmergedTree = true).fetchSemanticsNodes().first { it.boundsInRoot.top > 400 }.boundsInRoot.center
                onAllNodes(isRoot()).onFirst().performMouseInput { click(tab) }
                settle()
                expectText("Use 8 chapters")
                click("Use 8 chapters")
                settle()
                onAllNodes(isRoot()).onFirst().performMouseInput {
                    moveTo(androidx.compose.ui.geometry.Offset(500f, 600f))
                    scroll(-5000f)
                }
                settle(500)
                onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(500f, 300f)) }
                settle(300)
                onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(300f, 533f)) }
                settle(400)
            }
        }
        failures.forEach { println("SHOT FAILED $it") }
        work.deleteRecursively()
        check(failures.isEmpty()) { "${failures.size} shots failed" }
    }
}
