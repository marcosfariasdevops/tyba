package io.gitlab.marcosfariasdev.tyba.desktop.shots

import io.gitlab.marcosfariasdev.tyba.core.download.declineArchiveOffer
import io.gitlab.marcosfariasdev.tyba.core.integrations.pref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.core.integrations.IntegrationSwitch
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performImeAction
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import io.gitlab.marcosfariasdev.tyba.core.library.setCategoryHidden
import io.gitlab.marcosfariasdev.tyba.core.library.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.core.library.WatchSession
import io.gitlab.marcosfariasdev.tyba.core.library.Playlist
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.core.download.ARCHIVE_CARD_SETTING
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.core.extension.ChatConnection
import io.gitlab.marcosfariasdev.tyba.core.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.core.extension.openRuntime
import io.gitlab.marcosfariasdev.tyba.core.extension.signedMessage
import io.gitlab.marcosfariasdev.tyba.core.library.*
import org.bouncycastle.math.ec.rfc8032.Ed25519
import java.security.SecureRandom
import io.gitlab.marcosfariasdev.tyba.core.player.*
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.App
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.setMain
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test

/** Renders every screen to build/shots/<size>/<name>.png. Run with `sh scripts/shots.sh [glob]` (excluded from `check`). One subclass per size so Gradle runs them in parallel forks. */
class PhoneShots : UiShots("phone", 411, 891, 2f)
class TabletShots : UiShots("tablet", 840, 1100, 1f)
class DesktopShots : UiShots("desktop", 1440, 900, 1f)

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
abstract class UiShots(private val sizeName: String, private val w: Int, private val h: Int, private val density: Float) {
    private val out = File(System.getProperty("shots.dir") ?: "build/shots")
    // why: one fork per size, so each owns its thumbnails dir and seed DB (no write races)
    private val thumbs = File(out, ".thumbs-$sizeName").apply { mkdirs() }.also(::makeThumbs)
    private val work = Files.createTempDirectory("shots-$sizeName").toFile()
    private val only = System.getProperty("shots.only")?.let { g -> Regex(g.split('*').joinToString(".*") { Regex.escape(it) }) }

    // why: seeding is slow; seed one file DB once and give every render its own copy (steps mutate the DB)
    private val seedDb: File by lazy {
        File(work, "seed.db").also { f ->
            val db = Room.databaseBuilder<TybaDatabase>(f.path).setDriver(BundledSQLiteDriver()).setJournalMode(RoomDatabase.JournalMode.TRUNCATE).build()
            runBlocking { seed(db, thumbs) }
            db.close()
        }
    }

    // why: never closed, so the chat session stays connected and does not reconnect during a shot
    private val scriptedChat = ChatConnector {
        val lines = File(System.getProperty("fixtures.dir"), "fake-channel/chat-frames.txt").readLines().filter { it.isNotBlank() }
        val ch = Channel<String>(Channel.UNLIMITED).also { c -> lines.forEach { c.trySend(it) } }
        object : ChatConnection {
            override val frames: ReceiveChannel<String> = ch
            override suspend fun send(frame: String) {}
            override suspend fun close() {}
        }
    }

    private class Env(val db: TybaDatabase, val library: Library, val ui: PlayerUi, val scope: Job)

    private fun env(seed: Boolean): Env {
        val builder = if (seed) Room.databaseBuilder<TybaDatabase>(seedDb.copyTo(File.createTempFile("render", ".db", work), overwrite = true).path) else Room.inMemoryDatabaseBuilder<TybaDatabase>()
        val db = builder.setDriver(BundledSQLiteDriver()).build()
        val libraryJob = SupervisorJob()
        val library = Library(db, scope = CoroutineScope(libraryJob + Dispatchers.IO), chatConnector = scriptedChat)
        val platform = ShotsPlatform()
        val controller = PlayerController(library, platform.engine, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        // not started: queued downloads stay as seeded rows and nothing touches the network
        return Env(db, library, PlayerUi(library, controller, platform, DownloadManager(library, ShotsHost)), libraryJob)
    }

    // virtual time: transitions and menu animations finish without wall-clock sleeps
    private fun ComposeUiTest.settle(ms: Long = 600) { mainClock.advanceTimeBy(ms); waitForIdle() }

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
            if (sig == last) same++ else { same = 0; last = sig }
        }
        settle(500) // crossfade of the last thumbnails
    }

    private fun ComposeUiTest.tap(matcher: androidx.compose.ui.test.SemanticsMatcher, unmerged: Boolean) {
        waitUntil(timeoutMillis = 5_000) { onAllNodes(matcher, useUnmergedTree = unmerged).fetchSemanticsNodes().isNotEmpty() }
        // why: a phone's settings list runs past the screen; a click outside it does nothing
        runCatching { onAllNodes(matcher, useUnmergedTree = unmerged).onFirst().performScrollTo() }
        onAllNodes(matcher, useUnmergedTree = unmerged).onFirst().performClick()
        onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(center); exit() }
        settle()
    }

    private fun ComposeUiTest.click(text: String) = tap(hasText(text) and hasClickAction(), false)
    private fun ComposeUiTest.clickDesc(d: String) = tap(hasContentDescription(d), true)
    // why: Subscriptions opens from the Feed's top bar (#9): an icon on a phone, a labelled button on wider layouts
    private fun ComposeUiTest.openSubscriptions() = tap((hasText("Subscriptions") or hasContentDescription("Subscriptions")) and hasClickAction(), false)

    private val failures = mutableListOf<String>()

    private fun shot(name: String, seed: Boolean = true, steps: ComposeUiTest.(Env) -> Unit = {}) {
        if (only?.matches(name) == false) return
        run {
            val e = env(seed)
            try { runDesktopComposeUiTest((w * density).toInt(), (h * density).toInt()) {
                val owner = object : LifecycleOwner {
                    val reg = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
                    override val lifecycle: Lifecycle get() = reg
                }
                setContent { CompositionLocalProvider(LocalDensity provides Density(this@UiShots.density), LocalLifecycleOwner provides owner) { App(e.library, e.ui, desktop = sizeName == "desktop") } }
                settle()
                fun capture(file: String) = ImageIO.write(onAllNodes(isRoot()).onFirst().captureToImage().toAwtImage(), "png", File(out, "$sizeName/$file.png").apply { parentFile.mkdirs() })
                try { steps(e) } catch (t: Throwable) { runCatching { capture("FAILED-$name") }; throw t }
                quiet()
                capture(name)
            } } catch (t: Throwable) { failures += "$sizeName/$name: ${t.message?.take(300)}" }
            e.ui.controller.let { runBlocking { it.close() } }
            // why: closing the DB under a running library flow crashes SQLite natively (SIGSEGV) and fails later shots with "Connection pool is closed"
            runBlocking { e.scope.cancelAndJoin() }
            e.db.close()
        }
    }

    private fun item(s: String, id: String) = PlayItem(s, id, ContentType.VIDEO, "Playing now: a fairly long title that should wrap", "https://x/$id", "c1", "Linus Tech Notes", thumbs.thumb(3))

    @Test
    fun all() {
        // why: the test thread is not the Swing EDT, and navigation's lifecycle insists on the main thread; Unconfined makes any thread count
        Dispatchers.setMain(Dispatchers.Unconfined)
        // why: FeedScreen refreshes once per process on start; with no network that would pop a "feeds failed" snackbar into every shot
        Class.forName("io.gitlab.marcosfariasdev.tyba.ui.FeedScreenKt").getDeclaredField("refreshedOnStart").apply { isAccessible = true }.setBoolean(null, true)
        fun density(d: FeedDensity, screen: LayoutScreen = LayoutScreen.FEED): ComposeUiTest.(Env) -> Unit = { e -> runBlocking { e.library.setDensity(screen, d) }; settle() }
        fun ComposeUiTest.library(section: String) { click("Library"); click(section) }
        // why: Settings is a gear in a phone's top bar and a pinned rail item elsewhere
        fun ComposeUiTest.settings(category: String? = null) {
            if (onAllNodes(hasContentDescription("Settings"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) clickDesc("Settings") else click("Settings")
            if (category != null) click(category)
        }
        // why: a settings category is one scrolling page of sections, on every size
        fun ComposeUiTest.scrollToText(t: String) {
            val lists = onAllNodes(hasScrollAction())
            val scrolled = lists.fetchSemanticsNodes().indices.reversed().any { runCatching { lists[it].performScrollToNode(hasText(t)) }.isSuccess }
            check(scrolled) { "no scrollable holds \"$t\"" }
        }
        // why: a media card has no text node; its title sits in the merged content description
        fun ComposeUiTest.expectCard(name: String) = waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription(name, substring = true)).fetchSemanticsNodes().isNotEmpty() }
        fun ComposeUiTest.card(name: String) = tap(hasContentDescription(name, substring = true) and hasClickAction(), false)
        // why: the scope picker is the avatar group in the search field, labelled only by its click label
        fun ComposeUiTest.chooseSources() = tap(SemanticsMatcher("opens the source picker") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Choose sources" }, false)
        shot("feed-auto")
        shot("feed-1", steps = density(FeedDensity(columns = 1)))
        shot("feed-2", steps = density(FeedDensity(columns = 2)))
        shot("feed-3", steps = density(FeedDensity(columns = 3)))
        shot("feed-4", steps = density(FeedDensity(columns = 4)))
        shot("feed-list", steps = density(FeedDensity.LIST))
        shot("layout-dialog") { e -> density(FeedDensity(list = true, columns = 2))(this, e); clickDesc("Layout") }
        shot("feed-layout-menu") { clickDesc("Layout") }
        shot("feed-archive-card") { e -> runBlocking { e.db.settings().delete(ARCHIVE_CARD_SETTING) }; settle() }
        shot("feed-filter-sheet") { clickDesc("Filter") }
        shot("feed-item-menu") { clickDesc("More") }
        shot("feed-list-item-menu") { e -> density(FeedDensity.LIST)(this, e); clickDesc("More") }
        fun ComposeUiTest.openMore() { onAllNodes(hasTestTag("chips-more")).onFirst().performClick(); settle() }
        fun ComposeUiTest.pickChip(t: String) { if (onAllNodes(hasText(t) and hasClickAction()).fetchSemanticsNodes().isEmpty()) openMore(); click(t) }
        shot("feed-type-filter") { pickChip("Podcast") }
        shot("feed-group") { pickChip("Retro") }
        shot("feed-category") { pickChip("Gaming") }
        shot("feed-category-more") { openMore() }
        shot("subscriptions-category") { openSubscriptions(); pickChip("Gaming") }
        shot("subscriptions-by-channel") { e -> runBlocking { e.db.settings().put(Setting(AUTO_CATEGORY_SETTING, "true")); e.db.settings().delete(VIDEO_CATEGORY_SETTING) }; openSubscriptions() }
        shot("settings-data-category-mode") { settings("Data & backup"); click("Categorize automatically") }
        shot("subscriptions") { openSubscriptions() }
        shot("subscriptions-group") { openSubscriptions(); click("Retro") }
        shot("subscriptions-channel-menu") { openSubscriptions(); click("Retro Bytes") }
        shot("groups") { openSubscriptions(); clickDesc("Manage groups") }
        val byChannel: ComposeUiTest.(Env) -> Unit = { e -> runBlocking { e.db.settings().put(Setting(AUTO_CATEGORY_SETTING, "true")); e.db.settings().delete(VIDEO_CATEGORY_SETTING) }; settle() }
        shot("groups-categories") { e -> byChannel(e); openSubscriptions(); clickDesc("Manage groups") }
        shot("groups-category-channels") { e -> byChannel(e); openSubscriptions(); clickDesc("Manage groups"); onAllNodes(hasScrollAction()).onLast().performScrollToNode(hasText("Music")); click("Music") }
        shot("groups-item-menu") { openSubscriptions(); clickDesc("Manage groups"); clickDesc("More") }
        shot("group-editor") { openSubscriptions(); clickDesc("Manage groups"); click("Retro") }
        shot("group-editor-new") { openSubscriptions(); clickDesc("Manage groups"); clickDesc("New group") }
        shot("group-editor-discard") {
            openSubscriptions(); clickDesc("Manage groups"); click("Retro")
            onAllNodes(hasSetTextAction()).onLast().performTextInput("New "); settle()
            clickDesc("Back")
        }
        shot("library-queue") { library("Queue") }
        shot("library-queue-playing") { e -> library("Queue"); e.ui.controller.open(item("rss", "p1")) }
        shot("library-history") { library("History") }
        shot("library-history-list") { e -> density(FeedDensity.LIST, LayoutScreen.HISTORY)(this, e); library("History") }
        shot("library-history-search") { library("History"); clickDesc("Search history"); onAllNodes(hasSetTextAction()).onLast().performTextInput("build"); settle() }
        shot("library-history-item-menu") { library("History"); clickDesc("More") }
        shot("library-history-stats") { library("History"); click("Stats") }
        shot("library-history-stats-month") { library("History"); click("Stats"); click("30 days") }
        shot("library-history-stats-year") { library("History"); click("Stats"); click("1 year") }
        shot("library-downloads") { library("Downloads") }
        shot("library-downloads-grid") { e -> density(FeedDensity.AUTO, LayoutScreen.DOWNLOADS)(this, e); library("Downloads") }
        shot("library-downloads-item-menu") { library("Downloads"); clickDesc("More") }
        shot("browse") { click("Browse") }
        // why: with every source in scope the ExploreBar is one "Sections" chip whose popup is grouped by source, so that popup is also the only source menu
        shot("browse-explore-source-menu") { click("Browse"); chooseSources() }
        shot("browse-explore-section-menu") { click("Browse"); click("Sections") }
        shot("browse-explore-recent") { click("Browse"); click("Sections"); click("Recent") }
        // why: picking a section narrows the scope to its source, which shows the source chip and the sections inline
        shot("browse-explore-one-source") { click("Browse"); click("Sections"); click("Trending") }
        // why: on desktop the header's search field comes first in the tree; it submits into Browse
        if (sizeName == "desktop") shot("browse-header-search") {
            onAllNodes(hasSetTextAction()).onFirst().apply { performTextInput("rust compiler internals"); performImeAction() }
            settle()
        }
        shot("browse-query") { click("Browse"); onAllNodes(hasSetTextAction()).onLast().performTextInput("rust compiler internals"); settle() }
        shot("settings") { settings() }
        shot("settings-playback") { settings("Playback") }
        shot("settings-playback-choice") { settings("Playback"); click("Default quality") }
        if (sizeName == "phone") shot("settings-playback-captions") { settings("Language"); onAllNodes(hasText("Preferred language") and hasClickAction()).onLast().performClick(); settle() }
        shot("settings-integrations") { settings("Third-party integrations") }
        shot("settings-integrations-on") { e ->
            kotlinx.coroutines.runBlocking {
                e.ui.library.set(IntegrationSwitch.SPONSORBLOCK.pref, true)
                e.ui.library.set(IntegrationSwitch.DEARROW.pref, true)
            }
            settings("Third-party integrations")
        }
        shot("settings-integrations-colour") { settings("Third-party integrations"); clickDesc("Colour of Sponsor") }
        shot("settings-downloads") { settings("Downloads") }
        shot("settings-extensions") { settings("Extensions") }
        // why: wide-only so the three stay distinct from their category's shot; they scroll to the section that was a page of its own
        if (sizeName != "phone") {
            shot("settings-integrations-dearrow") { settings("Third-party integrations"); scrollToText("DeArrow") }
            shot("settings-downloads-location") { settings("Downloads"); scrollToText("Location") }
            shot("settings-extensions-installed") { settings("Extensions"); scrollToText("Installed") }
        }
        shot("settings-data") { settings("Data & backup") }
        shot("settings-devices") { settings("Devices") }
        shot("settings-devices-pair") { settings("Devices"); click("Pair a device"); waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Or its address")).fetchSemanticsNodes().isNotEmpty() } }
        shot("settings-about") { settings("About") }
        shot("settings-about-changelog") { settings("About"); click("What's new") }
        shot("settings-about-libraries") { settings("About"); click("Open source projects") }
        shot("mini-player") { e -> e.ui.controller.open(item("rss", "p1")) }
        shot("player") { e -> e.ui.open(item("rss", "p1")) }
        shot("mini-player-audio-only") { e -> runBlocking { e.db.settings().put(Setting(AUDIO_ONLY_SETTING, "true")) }; e.ui.controller.open(item("rss", "p1")) }
        fun ComposeUiTest.musicPlayer(e: Env) {
            runBlocking {
                e.db.settings().put(Setting(AUDIO_ONLY_SETTING, "true"))
                e.library.clearQueue()
                listOf("Paper Lanterns" to "Kite Season", "Glasshouse" to "Mira Vale", "Low Orbit" to "Neon Harbor", "Saltwater Radio" to "The Quiet Fleet", "Northbound" to "Kite Season", "Amber Hours" to "Mira Vale")
                    .forEachIndexed { i, (t, a) -> e.library.enqueue(PlayItem("rss", "q$i", ContentType.MUSIC, t, "https://x/q$i", "a$i", a, thumbs.square(i + 2), 180L + i * 17)) }
            }
            e.ui.open(PlayItem("fake-channel", "up1", ContentType.MUSIC, "Slow Tide", "https://fake-channel.example.com/watch/up1", "fc-full", "Neon Harbor", thumbs.square(1), 214))
        }
        shot("music-player") { e -> musicPlayer(e) }
        shot("music-player-queue") { e -> musicPlayer(e); if (sizeName == "phone") click("NEXT") }
        shot("player-audio-only") { e -> runBlocking { e.db.settings().put(Setting(AUDIO_ONLY_SETTING, "true")) }; e.ui.open(item("rss", "p1")) }
        // the queue panel is always part of the expanded player (below the video, or a side panel when wide)
        shot("player-queue") { e -> e.ui.open(item("rss", "p1")) }
        shot("empty-feed", seed = false)
        shot("empty-subscriptions", seed = false) { openSubscriptions() }
        shot("empty-groups", seed = false) { openSubscriptions(); clickDesc("Manage groups") }
        shot("empty-queue", seed = false) { library("Queue") }
        shot("empty-history", seed = false) { library("History") }
        shot("empty-downloads", seed = false) { library("Downloads") }
        shot("empty-browse", seed = false) { click("Browse") }
        shot("empty-settings-extensions", seed = false) { settings("Extensions") }
        fun ComposeUiTest.channel(tab: String? = null) { openSubscriptions(); click("Fake Channel"); if (tab != null) click(tab) }
        // why: the fixture's search results belong to the unsubscribed fc-shorts creator
        fun ComposeUiTest.search() { click("Browse"); onAllNodes(hasSetTextAction()).onLast().performTextInput("cats"); onAllNodes(hasSetTextAction()).onLast().performImeAction(); settle() }
        shot("channel") { channel() }
        shot("channel-shorts") { channel("Shorts") }
        shot("channel-live") { channel("Live") }
        shot("channel-playlists") { channel("Playlists") }
        shot("channel-community") { channel("Community") }
        shot("channel-community-more") { channel("Community"); onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Load more")); click("Load more") }
        shot("remote-playlist") { channel("Playlists"); card("Starters") }
        shot("channel-subscribe-dialog") { search(); clickDesc("More"); click("Subscribe to Shorts Only") }
        shot("channel-single-tab") { search(); click("Shorts Only") }
        fun ComposeUiTest.expectText(t: String) = waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty() }
        shot("browse-sources") { click("Browse"); chooseSources(); expectText("Fake Videos"); expectText("Fake Live") }
        shot("browse-sources-search") { search(); chooseSources(); expectText("Fake Videos"); expectText("Fake Live") }
        shot("browse-back-from-channel") { search(); click("Shorts Only"); clickDesc("Back"); expectCard("cats 1") }
        shot("browse-back-from-video") { e -> search(); card("cats 1"); e.ui.expanded = false; settle(); expectCard("cats 1") }
        shot("browse-back-from-playlist") {
            click("Browse"); onAllNodes(hasSetTextAction()).onLast().performTextInput("Fake"); onAllNodes(hasSetTextAction()).onLast().performImeAction(); settle()
            click("Fake Channel")
            click("Playlists"); card("Starters"); clickDesc("Back"); clickDesc("Back"); expectCard("Fake 1")
        }
        fun ComposeUiTest.fcPlayer(e: Env) = e.ui.open(PlayItem("fake-channel", "up1", ContentType.VIDEO, "Upload 1", "https://fake-channel.example.com/watch/up1", "fc-full", "Fake Channel"))
        shot("player-tabs") { e -> fcPlayer(e); expectText("Queue"); expectText("Up next"); expectText("Chapters") }
        shot("player-chat") { e ->
            e.ui.open(PlayItem("fake-channel", "lv0", ContentType.LIVE, "Live now", "https://fake-channel.example.com/watch/lv0", "fc-full", "Fake Channel"))
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("hello chat", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            expectText("Chat")
        }
        fun ComposeUiTest.fcOpen(e: Env, id: String, mode: CommentsMode? = null, positionMillis: Long? = null, type: ContentType = ContentType.VIDEO) {
            mode?.let { runBlocking { e.library.set(CommentsModePref, it) } }
            positionMillis?.let { shotPosition = it }
            e.ui.open(PlayItem("fake-channel", id, type, "Item $id", "https://fake-channel.example.com/watch/$id", "fc-full", "Fake Channel"))
        }
        // why: the overlay's frame loop never lets waitForIdle return while the clock auto-advances, so these shots step virtual time by hand
        fun ComposeUiTest.drift() { mainClock.autoAdvance = false; settle(3000) }
        shot("player-parts") { e -> fcOpen(e, "pt1"); expectText("Parts") }
        shot("player-episodes") { e -> fcOpen(e, "ep1"); expectText("Episodes") }
        shot("player-comments-panel") { e -> fcOpen(e, "up1", CommentsMode.PANEL, 120_000); expectText("Comments") }
        shot("player-comments-overlay") { e -> fcOpen(e, "up1", CommentsMode.OVERLAY, 120_000); drift() }
        shot("player-chat-overlay") { e -> fcOpen(e, "lv0", CommentsMode.OVERLAY, type = ContentType.LIVE); drift() }
        shot("player-no-chat") { e -> fcPlayer(e); expectText("Up next"); check(onAllNodes(hasText("Chat")).fetchSemanticsNodes().isEmpty()) { "Chat tab on a VOD" } }
        shot("player-tabs-up-next") { e -> fcPlayer(e); click("Up next"); expectCard("Related video 1") }
        shot("player-tabs-chapters") { e -> fcPlayer(e); click("Chapters"); expectText("Main part") }
        shot("player-tabs-empty-queue") { e -> runBlocking { e.library.clearQueue() }; fcPlayer(e); click("Up next"); expectCard("Related video 1") }
        shot("player-like-toggle") { e -> fcPlayer(e); click("Like"); expectText("Liked") }
        shot("player-disliked") { e -> runBlocking { e.library.toggleBuiltin(BuiltinPlaylist.DISLIKED, item("rss", "p1")) }; e.ui.open(item("rss", "p1")); expectText("Disliked") }
        shot("player-save-picker") { e -> fcPlayer(e); onAllNodes(hasText("Save to playlist…") and hasClickAction()).onFirst().performScrollTo().performClick(); expectText("New playlist") }
        // why: a playlist card's text is cleared for its merged description, so cards are found by description
        fun ComposeUiTest.playlist(name: String) {
            val card = hasContentDescription(name, substring = true) and hasClickAction()
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription("Liked", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            onAllNodes(hasScrollAction()).onLast().performScrollToNode(card)
            tap(card, false)
        }
        shot("library-playlists") { library("Playlists"); waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription("Disliked", substring = true)).fetchSemanticsNodes().isNotEmpty() } }
        shot("library-playlist-open") { library("Playlists"); playlist("Retro computing"); expectText("Shuffle") }
        shot("library-playlist-synced") { library("Playlists"); playlist("Synced starters"); expectText("Sync now") }
        shot("library-playlist-import") { library("Playlists"); clickDesc("Add from link"); expectText("Add a playlist from a link") }
        shot("settings-integrations-ryd") { e ->
            runBlocking { e.ui.library.set(IntegrationSwitch.RYD.pref, true) }
            settings("Third-party integrations")
            scrollToText("Return YouTube Dislike")
            expectText("Show dislike counts")
        }
        shot("settings-extension-page") { settings("Extensions"); click("Fake Channel"); expectText("Can reach") }
        shot("settings-extension-instances") { settings("Extensions"); click("Fake Live"); expectText("mirror-one.example.net") }
        shot("settings-extensions-no-instances-section") { settings("Extensions"); check(onAllNodes(hasText("Instances")).fetchSemanticsNodes().isEmpty()) { "Instances section still on the list" } }
        shot("settings-language") { settings("Language") }
        if (sizeName != "phone") shot("settings-extensions-manual") { settings("Extensions"); scrollToText("Install manually") }
        fun lang(tag: String): ComposeUiTest.(Env) -> Unit = { e -> runBlocking { e.db.settings().put(io.gitlab.marcosfariasdev.tyba.core.library.Setting("device.language", tag)) }; settle() }
        shot("feed-pt-br", steps = lang("pt-BR"))
        shot("feed-zh", steps = lang("zh-CN"))
        shot("settings-extensions-pt-br") { e -> lang("pt-BR")(this, e); if (onAllNodes(hasContentDescription("Configurações"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) clickDesc("Configurações") else click("Configurações"); click("Extensões"); expectText("Instalar manualmente") }
        shot("settings-language-switch") { settings("Language"); click("System default"); click("简体中文"); settle(); expectText("语言") }
        shot("feed-members-only", steps = density(FeedDensity(columns = 2)))
        shot("player-members-only") { e -> e.ui.open(PlayItem("fake-channel", "up2", ContentType.VIDEO, "Upload 2", "https://fake-channel.example.com/watch/up2", "fc-full", "Fake Channel", thumbs.thumb(2), 422, membersOnly = true)) }
        failures.forEach { println("SHOT FAILED $it") }
        work.deleteRecursively()
        check(failures.isEmpty()) { "${failures.size} shots failed" }
    }
}

private suspend fun seed(db: TybaDatabase, thumbs: File) {
    val lib = Library(db, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO))
    val now = System.currentTimeMillis()
    val h = 3_600_000L
    val names = listOf(
        "fake-tube" to listOf("Linus Tech Notes", "Retro Bytes", "The Compiler Hour", "Mountain Daily", "Pixel Kitchen", "Quiet Engineering"),
        "fake-live" to listOf("Night Owl Radio TV", "Speedrun Arena", "Chess After Dark"),
        RSS_SOURCE to listOf("Slow Software Podcast", "Deep Dive Audio", "Weekly Changelog"),
    )
    val subs = names.flatMap { (src, ns) -> ns.mapIndexed { i, n -> Subscription(src, "$src-$i", n, "https://example.com/$src/$i", null, now - 30 * 24 * h, now - h) } }
    db.subscriptions().insertIgnore(subs)
    // why: a real signed, runnable fake extension (channel features), subscribed without the network
    val chan = Subscription("fake-channel", "fc-full", "Fake Channel", "https://fake-channel.example.com/c/fc-full", null, now - 5 * 24 * h, now - h)
    db.subscriptions().insertIgnore(listOf(chan))
    val groups = listOf("Retro" to setOf("fake-tube-1", "fake-tube-2", "fake-live-1", "fc-full"), "Podcasts" to setOf("rss-0", "rss-1", "rss-2"), "Night shift" to setOf("fake-live-0", "fake-live-2"))
    groups.forEachIndexed { i, (n, ids) ->
        val id = db.groups().insert(Group(name = n, position = i, allChannels = false))
        db.groups().addMembers((subs + chan).filter { it.creatorId in ids || (it.source == RSS_SOURCE && "rss-${it.creatorId.substringAfterLast('-')}" in ids) }.map { GroupMember(id, it.source, it.creatorId) })
    }
    val titles = listOf(
        "Why our build takes 40 minutes and what we did about it", "Short", "A genuinely very long title that keeps going to see how two lines wrap and truncate in the list row: part 2 of 14",
        "Rebuilding a 1987 home computer from scratch", "Live: late night coding session", "Episode 112: the cost of abstractions", "Kotlin 2.4 in five minutes", "Trail report: Alps in November",
    )
    val musicTitles = listOf("Neon Harbor - Slow Tide (Official Audio)", "Paper Lanterns - Northbound", "Velvet Static - 3AM Drive")
    val types = listOf(ContentType.VIDEO, ContentType.MUSIC, ContentType.VIDEO, ContentType.VIDEO, ContentType.LIVE, ContentType.PODCAST, ContentType.VIDEO, ContentType.VIDEO)
    val items = (0 until 40).map { i ->
        val s = subs[(i * 5) % subs.size]
        val t = if (s.source == RSS_SOURCE) ContentType.PODCAST else if (s.source == "fake-live" && i % 3 == 0) ContentType.LIVE else types[i % types.size].let { if (it == ContentType.PODCAST) ContentType.VIDEO else it }
        FeedItem(
            s.source, "i$i", s.creatorId, s.name, t, if (t == ContentType.MUSIC) musicTitles[(i / 8) % musicTitles.size] else titles[i % titles.size] + if (i >= 8) " #${i / 8 + 1}" else "", "https://example.com/v/$i",
            if (t == ContentType.PODCAST || t == ContentType.MUSIC) thumbs.square(i) else thumbs.thumb(i), if (t == ContentType.LIVE) null else if (t == ContentType.MUSIC) 214L else listOf(95L, 612L, 1822L, 3725L, 7260L, 45L)[i % 6], now - (i * 3L + 1) * h, now,
            membersOnly = i % 7 == 3 && t != ContentType.PODCAST,
        )
    }
    db.feed().upsertAll(items)
    val cats = listOf("Science & Technology", "Gaming", "Music", "Education", "Entertainment", "Science & Technology", "Travel & Events", "Howto & Style")
    items.forEachIndexed { i, f -> if (f.source != RSS_SOURCE) db.itemCategories().put(ItemCategory(f.source, f.itemId, cats[i % cats.size])) }
    subs.forEachIndexed { i, s -> if (s.source != RSS_SOURCE) db.subscriptions().setCategory(s.source, s.creatorId, cats[i % cats.size]) }
    subs.filter { it.source != RSS_SOURCE }.groupBy { cats[subs.indexOf(it) % cats.size] }.entries.forEachIndexed { i, (c, ofCategory) ->
        val id = db.groups().insert(Group(name = c, position = groups.size + i, autoCategory = c))
        db.groups().addMembers(ofCategory.map { GroupMember(id, it.source, it.creatorId) })
    }
    lib.setCategoryHidden("Travel & Events", true)
    db.settings().put(Setting(VIDEO_CATEGORY_SETTING, "true"))
    // why: shots must not change with the host's accent or light/dark setting
    db.settings().put(Setting(THEME_PALETTE_SETTING, "TYBA"))
    db.settings().put(Setting(THEME_MODE_SETTING, "DARK"))
    lib.declineArchiveOffer()
    lib.toggleBuiltin(BuiltinPlaylist.LIKED, items[20].toPlayItem())
    lib.toggleBuiltin(BuiltinPlaylist.DISLIKED, items[21].toPlayItem())
    lib.toggleBuiltin(BuiltinPlaylist.DISLIKED, items[22].toPlayItem())
    items.drop(23).take(5).forEach { lib.toggleBuiltin(BuiltinPlaylist.LIKED, it.toPlayItem()) }
    lib.builtinPlaylist(BuiltinPlaylist.WATCH_LATER).id.let { wl -> items.drop(28).take(7).forEach { lib.addToPlaylist(wl, it.toPlayItem()) } }
    lib.createPlaylist("Retro computing").let { p -> listOf(3, 11, 19, 27, 35, 2, 10).forEach { lib.addToPlaylist(p, items[it].toPlayItem()) } }
    lib.createPlaylist("Podcasts to finish").let { p -> items.filter { it.type == ContentType.PODCAST }.take(4).forEach { lib.addToPlaylist(p, it.toPlayItem()) } }
    lib.createPlaylist("Empty for later")
    db.playlists().insert(Playlist(name = "Synced starters", createdAtMillis = now, remoteSource = "fake-channel", remoteId = "starters", syncedAtMillis = now)).let { p ->
        db.playlists().insertEntries(listOf(4, 12, 20).mapIndexed { i, n -> items[n].let { f -> PlaylistEntry(p, f.source, f.itemId, f.type, f.title, f.url, f.creatorId, f.creatorName, f.thumbnail, f.durationSeconds, i, now) } })
    }
    // history: finished, partial and a podcast
    items.take(6).forEachIndexed { i, f ->
        val dur = (f.durationSeconds ?: 600) * 1000
        db.history().upsert(HistoryEntry(f.source, f.itemId, f.type, f.title, f.url, f.creatorId, f.creatorName, f.thumbnail,
            if (i % 2 == 0) dur else dur / 3, dur, now - i * 5 * h, finished = i % 2 == 0))
    }
    items.drop(6).take(4).forEachIndexed { i, f -> db.history().upsert(HistoryEntry(f.source, f.itemId, f.type, f.title, f.url, f.creatorId, f.creatorName, f.thumbnail, 120_000, 900_000, now - (30 + i * 20) * h)) }
    // watch sessions over the last week, uneven per channel and day
    items.take(12).forEachIndexed { i, f ->
        repeat(1 + i % 3) { k ->
            val start = now - ((i * 13 + k * 29) % 7) * 24 * h - k * h
            db.watchSessions().upsert(WatchSession(f.source, f.itemId, f.type, f.title, f.creatorId, f.creatorName, start, start + 3_000_000, (10 + (i * 17 + k * 11) % 50) * 60_000L))
        }
    }
    // queue
    items.drop(10).take(4).forEach { lib.enqueue(it.toPlayItem()) }
    // downloads in every state
    // why: the last one runs with no known size, to show the indeterminate bar
    val states = listOf(DownloadStatus.DONE, DownloadStatus.RUNNING, DownloadStatus.QUEUED, DownloadStatus.PAUSED, DownloadStatus.FAILED, DownloadStatus.MISSING, DownloadStatus.DONE, DownloadStatus.RUNNING)
    states.forEachIndexed { i, st ->
        val f = items[14 + i]
        db.downloads().upsert(DownloadEntry(f.source, f.itemId, f.type, f.title, f.url, f.creatorId, f.creatorName, f.thumbnail, f.durationSeconds,
            if (i % 2 == 0) DownloadKind.MANUAL else DownloadKind.ARCHIVE, st, audioOnly = i == 6, pinned = i == 0,
            path = if (st == DownloadStatus.DONE) "/home/user/.local/share/tyba/downloads/${f.itemId}.mkv" else null,
            sizeBytes = if (st == DownloadStatus.DONE) 480_000_000L else 0, downloadedBytes = if (st == DownloadStatus.RUNNING || st == DownloadStatus.PAUSED) 150_000_000L else 0,
            totalBytes = if (i == 7) null else 400_000_000L, error = if (st == DownloadStatus.FAILED) "HTTP 503" else null, createdAtMillis = now - i * h,
            completedAtMillis = if (st == DownloadStatus.DONE) now - i * h else null))
    }
    // extensions: a repo and two installed
    val repo = "https://extensions.example.org/index.json"
    db.extensions().insertRepos(listOf(Repo(repo, java.util.Base64.getEncoder().encodeToString(ByteArray(32) { it.toByte() }), now - 20 * 24 * h)))
    listOf("fake-tube" to "Fake Tube", "fake-live" to "Fake Live").forEach { (id, n) ->
        val m = """{"id":"$id","name":"$n","version":"1.2.0","minApi":"1.0.0","domains":["$id.example.com"],${if (id == "fake-live") "\"userDomains\":true," else ""}"capabilities":["search","feed","streams","detail"]}"""
        db.extensions().upsertInstalled(InstalledExtension(id, repo, n, "1.2.0", m, "", "sig", now - 10 * 24 * h))
        db.extensions().addGrants(listOf(Grant(id, "$id.example.com")))
        if (id == "fake-live") db.extensions().addGrants(listOf(Grant(id, "mirror-one.example.net"), Grant(id, "mirror-two.example.net")))
    }
    val fixtures = File(checkNotNull(System.getProperty("fixtures.dir")) { "fixtures.dir is not set: run the shots through the :desktop:shots task" })
    // why: each fixture is a real signed extension with its own repo row and key
    suspend fun install(id: String, name: String, repoUrl: String) {
        val dir = File(fixtures, id)
        val manifest = File(dir, "manifest.json").readBytes()
        val bundle = File(dir, "dist/index.js").readBytes()
        val secret = ByteArray(Ed25519.SECRET_KEY_SIZE).also { Ed25519.generatePrivateKey(SecureRandom(), it) }
        val public = ByteArray(Ed25519.PUBLIC_KEY_SIZE).also { Ed25519.generatePublicKey(secret, 0, it, 0) }
        val msg = signedMessage(manifest, bundle)
        val sig = ByteArray(Ed25519.SIGNATURE_SIZE).also { Ed25519.sign(secret, 0, msg, 0, msg.size, it, 0) }
        val b64 = java.util.Base64.getEncoder()
        db.extensions().insertRepos(listOf(Repo(repoUrl, b64.encodeToString(public), now - 20 * 24 * h)))
        db.extensions().upsertInstalled(InstalledExtension(id, repoUrl, name, "1.0.0", manifest.decodeToString(), bundle.decodeToString(), b64.encodeToString(sig), now - 10 * 24 * h))
    }
    install("fake-channel", "Fake Channel", "https://fixtures.example.org/index.json")
    install("fake-sources", "Fake Sources", "https://fixtures-sources.example.org/index.json")
    lib.openRuntime("fake-channel")!!.use { check(it.creator("fc-full").tabs.size == 5) }
}

private fun File.thumb(i: Int) = "file://" + File(this, "t${i % 8}.png").absolutePath

private fun File.square(i: Int) = "file://" + File(this, "s${i % 8}.png").absolutePath

private fun makeThumbs(dir: File) {
    val colors = listOf(0x7B2FF7 to 0xF107A3, 0x0F2027 to 0x2C5364, 0xFF512F to 0xDD2476, 0x11998E to 0x38EF7D, 0xF2994A to 0xF2C94C, 0x4568DC to 0xB06AB3, 0x232526 to 0x414345, 0xEB3349 to 0xF45C43)
    colors.forEachIndexed { i, (a, b) ->
        val img = BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.paint = GradientPaint(0f, 0f, java.awt.Color(a), 320f, 180f, java.awt.Color(b))
        g.fillRect(0, 0, 320, 180)
        g.dispose()
        ImageIO.write(img, "png", File(dir, "t$i.png"))
        // podcast cover art is square
        ImageIO.write(img.getSubimage(70, 0, 180, 180), "png", File(dir, "s$i.png"))
    }
}
