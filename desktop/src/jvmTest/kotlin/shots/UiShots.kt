package io.gitlab.marcosfariasdev.tyba.desktop.shots

import io.gitlab.marcosfariasdev.tyba.core.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.core.integrations.setIntegrationSwitch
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
import io.gitlab.marcosfariasdev.tyba.core.library.PlaylistEntry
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
import io.gitlab.marcosfariasdev.tyba.core.download.setArchiveCardDone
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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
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
            runBlocking { seed(Library(db, scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)), thumbs) }
            db.close()
        }
    }

    private class FakeEngine : PlayerEngine {
        val s = MutableStateFlow(EngineState())
        var position = 754_000L
        override val state: StateFlow<EngineState> = s
        override val events = emptyFlow<EngineEvent>()
        override fun load(source: MediaSource) {
            s.value = EngineState(
                loaded = true, positionMillis = position, durationMillis = 1_822_000, bufferedMillis = 1_100_000, playing = true,
                videoHeights = listOf(360, 720, 1080), audioTracks = listOf(Track("a1", "English", "en"), Track("a2", "Portuguese", "pt")),
                selectedAudio = "a1", subtitleTracks = listOf(Track("s1", "English", "en")),
            )
        }
        override fun play() {}
        override fun pause() {}
        override fun stop() { s.value = EngineState() }
        override fun seekTo(millis: Long) {}
        override fun seekToLiveEdge() {}
        override fun setSpeed(speed: Float) {}
        override fun setVolume(volume: Float) {}
        override fun setMuted(muted: Boolean) {}
        override fun setMaxHeight(height: Int?) {}
        override fun selectAudio(trackId: String) {}
        override fun selectSubtitle(trackId: String?) {}
        override fun frameStep(forward: Boolean) {}
        override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean) {}
        override fun release() {}
    }

    private class FakePlatform : PlayerPlatform {
        override val engine: PlayerEngine = FakeEngine()
        @Composable override fun VideoSurface(modifier: Modifier) { Box(modifier.background(Color(0xFF101014))) }
        override val fullscreen: StateFlow<Boolean> = MutableStateFlow(false)
        override fun setFullscreen(on: Boolean) {}
        override val inPictureInPicture: StateFlow<Boolean> = MutableStateFlow(false)
        override suspend fun screenshot(): String? = null
    }

    private object FakeHost : DownloadHost {
        override fun locations() = listOf(DownloadLocation("/home/user/.local/share/tyba/downloads"), DownloadLocation("/home/user/Videos/tyba"))
        override fun unmetered() = true
        override val muxExtension = "mkv"
        override val supportsManifests = true
        override suspend fun mux(video: File, audio: File, out: File) {}
        override suspend fun fetchManifest(url: String, headers: Map<String, String>, maxHeight: Int?, audioOnly: Boolean, out: File, onProgress: (Long) -> Unit) {}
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

    private class Env(val library: Library, val ui: PlayerUi)

    private fun env(seed: Boolean): Env {
        val builder = if (seed) Room.databaseBuilder<TybaDatabase>(seedDb.copyTo(File.createTempFile("render", ".db", work), overwrite = true).path) else Room.inMemoryDatabaseBuilder<TybaDatabase>()
        val library = Library(builder.setDriver(BundledSQLiteDriver()).build(), scope = CoroutineScope(SupervisorJob() + Dispatchers.IO), chatConnector = scriptedChat)
        val platform = FakePlatform()
        val controller = PlayerController(library, platform.engine, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        // not started: queued downloads stay as seeded rows and nothing touches the network
        return Env(library, PlayerUi(library, controller, platform, DownloadManager(library, FakeHost)))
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
        onAllNodes(matcher, useUnmergedTree = unmerged).onFirst().performClick()
        onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(center); exit() }
        settle()
    }

    private fun ComposeUiTest.click(text: String) = tap(hasText(text) and hasClickAction(), false)
    private fun ComposeUiTest.clickDesc(d: String) = tap(hasContentDescription(d), true)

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
                steps(e)
                quiet()
                val f = File(out, "$sizeName/$name.png").apply { parentFile.mkdirs() }
                ImageIO.write(onAllNodes(isRoot()).onFirst().captureToImage().toAwtImage(), "png", f)
            } } catch (t: Throwable) { failures += "$sizeName/$name: ${t.message?.take(300)}" }
            e.ui.controller.let { runBlocking { it.close() } }
            e.library.db.close()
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
        shot("feed-auto")
        shot("feed-1", steps = density(FeedDensity(columns = 1)))
        shot("feed-2", steps = density(FeedDensity(columns = 2)))
        shot("feed-3", steps = density(FeedDensity(columns = 3)))
        shot("feed-4", steps = density(FeedDensity(columns = 4)))
        shot("feed-list", steps = density(FeedDensity.LIST))
        shot("layout-dialog") { e -> density(FeedDensity(list = true, columns = 2))(this, e); clickDesc("Layout") }
        shot("feed-layout-menu") { clickDesc("Layout") }
        shot("feed-archive-card") { e -> runBlocking { e.library.db.settings().delete(ARCHIVE_CARD_SETTING) }; settle() }
        shot("feed-type-filter") { click("Podcast") }
        shot("feed-filter-sheet") { clickDesc("Filter") }
        shot("feed-item-menu") { clickDesc("More") }
        shot("feed-list-item-menu") { e -> density(FeedDensity.LIST)(this, e); clickDesc("More") }
        shot("feed-group") { click("Retro") }
        shot("feed-category") { onAllNodes(hasText("Gaming") and hasClickAction()).onFirst().performScrollTo(); click("Gaming") }
        shot("feed-category-more") { onAllNodes(hasText("More") and hasClickAction()).onFirst().performScrollTo().performClick() }
        shot("subscriptions-category") { click("Subscriptions"); click("Gaming") }
        shot("subscriptions-by-channel") { e -> runBlocking { e.library.db.settings().put(Setting(AUTO_CATEGORY_SETTING, "true")); e.library.db.settings().delete(VIDEO_CATEGORY_SETTING) }; click("Subscriptions") }
        shot("settings-data-category-mode") { settings("Data & backup"); click("Categorize automatically") }
        shot("subscriptions") { click("Subscriptions") }
        shot("subscriptions-group") { click("Subscriptions"); click("Retro") }
        shot("subscriptions-channel-menu") { click("Subscriptions"); click("Retro Bytes") }
        shot("groups") { click("Subscriptions"); clickDesc("Manage groups") }
        shot("groups-item-menu") { click("Subscriptions"); clickDesc("Manage groups"); clickDesc("More") }
        shot("group-editor") { click("Subscriptions"); clickDesc("Manage groups"); click("Retro") }
        shot("group-editor-new") { click("Subscriptions"); clickDesc("Manage groups"); clickDesc("New group") }
        shot("group-editor-discard") {
            click("Subscriptions"); clickDesc("Manage groups"); click("Retro")
            onAllNodes(hasSetTextAction()).onLast().performTextInput("New "); settle()
            clickDesc("Back")
        }
        shot("library-queue") { library("Queue") }
        shot("library-queue-playing") { e -> library("Queue"); e.ui.controller.open(item("rss", "p1")) }
        shot("library-history") { library("History") }
        shot("library-history-list") { e -> density(FeedDensity.LIST, LayoutScreen.HISTORY)(this, e); library("History") }
        shot("library-history-search") { library("History"); clickDesc("Search history"); onAllNodes(hasSetTextAction()).onLast().performTextInput("build"); settle() }
        shot("library-history-item-menu") { library("History"); clickDesc("More") }
        shot("library-downloads") { library("Downloads") }
        shot("library-downloads-grid") { e -> density(FeedDensity.AUTO, LayoutScreen.DOWNLOADS)(this, e); library("Downloads") }
        shot("library-downloads-item-menu") { library("Downloads"); clickDesc("More") }
        shot("browse") { click("Browse") }
        shot("browse-explore-section-menu") { click("Browse"); clickDesc("Section") }
        shot("browse-explore-recent") { click("Browse"); clickDesc("Section"); click("Recent") }
        shot("browse-explore-source-menu") { click("Browse"); click("All") }
        shot("browse-explore-one-source") { click("Browse"); click("All"); click("Fake Channel") }
        // why: on desktop the header's search field comes first in the tree; it submits into Browse
        if (sizeName == "desktop") shot("browse-header-search") {
            onAllNodes(hasSetTextAction()).onFirst().apply { performTextInput("rust compiler internals"); performImeAction() }
            settle()
        }
        shot("browse-query") { click("Browse"); onAllNodes(hasSetTextAction()).onLast().performTextInput("rust compiler internals"); settle() }
        shot("settings") { settings() }
        shot("settings-playback") { settings("Playback") }
        shot("settings-playback-choice") { settings("Playback"); click("Default quality") }
        if (sizeName == "phone") shot("settings-playback-captions") { settings("Playback"); click("Preferred language") }
        shot("settings-integrations") { settings("Third-party integrations") }
        shot("settings-integrations-on") { e ->
            kotlinx.coroutines.runBlocking {
                e.ui.library.setIntegrationSwitch(IntegrationSwitch.SPONSORBLOCK, true)
                e.ui.library.setIntegrationSwitch(IntegrationSwitch.DEARROW, true)
            }
            settings("Third-party integrations")
        }
        shot("settings-integrations-colour") { settings("Third-party integrations"); clickDesc("Colour of Sponsor") }
        shot("settings-downloads") { settings("Downloads") }
        shot("settings-extensions") { settings("Extensions") }
        // why: a section is its own page only beside the settings rail; on a phone it is a header, not a link
        if (sizeName != "phone") {
            shot("settings-integrations-dearrow") { settings("Third-party integrations"); click("DeArrow") }
            shot("settings-downloads-location") { settings("Downloads"); click("Location") }
            shot("settings-extensions-installed") { settings("Extensions"); click("Installed") }
        }
        shot("settings-data") { settings("Data & backup") }
        shot("settings-about") { settings("About") }
        shot("settings-about-changelog") { settings("About"); click("What's new") }
        shot("settings-about-libraries") { settings("About"); click("Open source projects") }
        shot("mini-player") { e -> e.ui.controller.open(item("rss", "p1")) }
        shot("player") { e -> e.ui.open(item("rss", "p1")) }
        shot("mini-player-audio-only") { e -> runBlocking { e.library.db.settings().put(Setting(AUDIO_ONLY_SETTING, "true")) }; e.ui.controller.open(item("rss", "p1")) }
        fun ComposeUiTest.musicPlayer(e: Env) {
            runBlocking {
                e.library.db.settings().put(Setting(AUDIO_ONLY_SETTING, "true"))
                e.library.clearQueue()
                listOf("Paper Lanterns" to "Kite Season", "Glasshouse" to "Mira Vale", "Low Orbit" to "Neon Harbor", "Saltwater Radio" to "The Quiet Fleet", "Northbound" to "Kite Season", "Amber Hours" to "Mira Vale")
                    .forEachIndexed { i, (t, a) -> e.library.enqueue(PlayItem("rss", "q$i", ContentType.MUSIC, t, "https://x/q$i", "a$i", a, thumbs.square(i + 2), 180L + i * 17)) }
            }
            e.ui.open(PlayItem("fake-channel", "up1", ContentType.MUSIC, "Slow Tide", "https://fake-channel.example.com/watch/up1", "fc-full", "Neon Harbor", thumbs.square(1), 214))
        }
        shot("music-player") { e -> musicPlayer(e) }
        shot("music-player-queue") { e -> musicPlayer(e); if (sizeName == "phone") click("NEXT") }
        shot("player-audio-only") { e -> runBlocking { e.library.db.settings().put(Setting(AUDIO_ONLY_SETTING, "true")) }; e.ui.open(item("rss", "p1")) }
        // the queue panel is always part of the expanded player (below the video, or a side panel when wide)
        shot("player-queue") { e -> e.ui.open(item("rss", "p1")) }
        shot("empty-feed", seed = false)
        shot("empty-subscriptions", seed = false) { click("Subscriptions") }
        shot("empty-groups", seed = false) { click("Subscriptions"); clickDesc("Manage groups") }
        shot("empty-queue", seed = false) { library("Queue") }
        shot("empty-history", seed = false) { library("History") }
        shot("empty-downloads", seed = false) { library("Downloads") }
        shot("empty-browse", seed = false) { click("Browse") }
        shot("empty-settings-extensions", seed = false) { settings("Extensions") }
        fun ComposeUiTest.channel(tab: String? = null) { click("Subscriptions"); click("Fake Channel"); if (tab != null) click(tab) }
        // why: the fixture's search results belong to the unsubscribed fc-shorts creator
        fun ComposeUiTest.search() { click("Browse"); onAllNodes(hasSetTextAction()).onLast().performTextInput("cats"); onAllNodes(hasSetTextAction()).onLast().performImeAction(); settle() }
        shot("channel") { channel() }
        shot("channel-shorts") { channel("Shorts") }
        shot("channel-live") { channel("Live") }
        shot("channel-playlists") { channel("Playlists") }
        shot("channel-community") { channel("Community") }
        shot("channel-community-more") { channel("Community"); onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Load more")); click("Load more") }
        shot("remote-playlist") { channel("Playlists"); click("Starters") }
        shot("channel-subscribe-dialog") { search(); clickDesc("More"); click("Subscribe to Shorts Only") }
        shot("channel-single-tab") { search(); click("Shorts Only") }
        fun ComposeUiTest.expectText(t: String) = waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty() }
        shot("browse-sources") { click("Browse"); click("All"); expectText("Fake Videos"); expectText("Fake Live") }
        shot("browse-sources-search") { search(); expectText("Fake Videos"); expectText("Fake Live") }
        shot("browse-back-from-channel") { search(); click("Shorts Only"); clickDesc("Back"); expectText("cats 1") }
        shot("browse-back-from-video") { e -> search(); click("cats 1"); e.ui.expanded = false; settle(); expectText("cats 1") }
        shot("browse-back-from-playlist") {
            click("Browse"); onAllNodes(hasSetTextAction()).onLast().performTextInput("Fake"); onAllNodes(hasSetTextAction()).onLast().performImeAction(); settle()
            // why: "Fake Channel" is also a source filter chip; the channel chip sits in the "Channels" row
            tap(hasText("Fake Channel") and hasClickAction() and hasAnyAncestor(hasContentDescription("Channels")), false)
            click("Playlists"); click("Starters"); clickDesc("Back"); clickDesc("Back"); expectText("Fake 1")
        }
        fun ComposeUiTest.fcPlayer(e: Env) = e.ui.open(PlayItem("fake-channel", "up1", ContentType.VIDEO, "Upload 1", "https://fake-channel.example.com/watch/up1", "fc-full", "Fake Channel"))
        shot("player-tabs") { e -> fcPlayer(e); expectText("Queue"); expectText("Up next"); expectText("Chapters") }
        shot("player-chat") { e ->
            e.ui.open(PlayItem("fake-channel", "lv0", ContentType.LIVE, "Live now", "https://fake-channel.example.com/watch/lv0", "fc-full", "Fake Channel"))
            waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("hello chat", substring = true)).fetchSemanticsNodes().isNotEmpty() }
            expectText("Chat")
        }
        fun ComposeUiTest.fcOpen(e: Env, id: String, mode: CommentsMode? = null, positionMillis: Long? = null, type: ContentType = ContentType.VIDEO) {
            mode?.let { runBlocking { e.library.setCommentsMode(it) } }
            positionMillis?.let { (e.ui.platform.engine as FakeEngine).position = it }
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
        shot("player-tabs-up-next") { e -> fcPlayer(e); click("Up next"); expectText("Related video 1") }
        shot("player-tabs-chapters") { e -> fcPlayer(e); click("Chapters"); expectText("Main part") }
        shot("player-tabs-empty-queue") { e -> runBlocking { e.library.clearQueue() }; fcPlayer(e); expectText("Related video 1") }
        shot("player-like-toggle") { e -> fcPlayer(e); click("Like"); expectText("Liked") }
        shot("player-disliked") { e -> runBlocking { e.library.toggleBuiltin(BuiltinPlaylist.DISLIKED, item("rss", "p1")) }; e.ui.open(item("rss", "p1")); expectText("Disliked") }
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
            runBlocking { e.ui.library.setIntegrationSwitch(IntegrationSwitch.RYD, true) }
            settings("Third-party integrations")
            // why: beside the rail each section is its own page; on a phone they share one list
            if (sizeName != "phone") click("Return YouTube Dislike") else onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Return YouTube Dislike"))
            expectText("Show dislike counts")
        }
        shot("settings-extension-page") { settings("Extensions"); if (sizeName != "phone") click("Installed"); click("Fake Channel"); expectText("Can reach") }
        shot("settings-extension-instances") { settings("Extensions"); if (sizeName != "phone") click("Installed"); click("Fake Live"); expectText("mirror-one.example.net") }
        shot("settings-extensions-no-instances-section") { settings("Extensions"); check(onAllNodes(hasText("Instances")).fetchSemanticsNodes().isEmpty()) { "Instances section still on the list" } }
        shot("settings-language") { settings("Language") }
        if (sizeName != "phone") shot("settings-extensions-manual") { settings("Extensions"); click("Install manually") }
        fun lang(tag: String): ComposeUiTest.(Env) -> Unit = { e -> runBlocking { e.library.db.settings().put(io.gitlab.marcosfariasdev.tyba.core.library.Setting("device.language", tag)) }; settle() }
        shot("feed-pt-br", steps = lang("pt-BR"))
        shot("feed-zh", steps = lang("zh-CN"))
        shot("settings-extensions-pt-br") { e -> lang("pt-BR")(this, e); if (onAllNodes(hasContentDescription("Configurações"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) clickDesc("Configurações") else click("Configurações"); click("Extensões"); expectText("Instalar manualmente") }
        shot("settings-language-switch") { settings("Language"); click("Language of the app"); click("简体中文"); settle(); expectText("语言") }
        shot("feed-members-only", steps = density(FeedDensity(columns = 2)))
        shot("player-members-only") { e -> e.ui.open(PlayItem("fake-channel", "up2", ContentType.VIDEO, "Upload 2", "https://fake-channel.example.com/watch/up2", "fc-full", "Fake Channel", thumbs.thumb(2), 422, membersOnly = true)) }
        failures.forEach { println("SHOT FAILED $it") }
        work.deleteRecursively()
        check(failures.isEmpty()) { "${failures.size} shots failed" }
    }
}

private suspend fun seed(lib: Library, thumbs: File) {
    val now = System.currentTimeMillis()
    val h = 3_600_000L
    val db = lib.db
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
    db.settings().put(Setting(VIDEO_CATEGORY_SETTING, "true"))
    // why: shots must not change with the host's accent or light/dark setting
    db.settings().put(Setting(THEME_PALETTE_SETTING, "TYBA"))
    db.settings().put(Setting(THEME_MODE_SETTING, "DARK"))
    lib.setArchiveCardDone()
    lib.toggleBuiltin(BuiltinPlaylist.LIKED, items[20].toPlayItem())
    lib.toggleBuiltin(BuiltinPlaylist.DISLIKED, items[21].toPlayItem())
    lib.toggleBuiltin(BuiltinPlaylist.DISLIKED, items[22].toPlayItem())
    items.drop(23).take(5).forEach { lib.toggleBuiltin(BuiltinPlaylist.LIKED, it.toPlayItem()) }
    lib.builtinPlaylist(BuiltinPlaylist.WATCH_LATER).id.let { wl -> items.drop(28).take(7).forEach { lib.addToPlaylist(wl, it.toPlayItem()) } }
    lib.createPlaylist("Retro computing").let { p -> listOf(3, 11, 19, 27, 35, 2, 10).forEach { lib.addToPlaylist(p, items[it].toPlayItem()) } }
    lib.createPlaylist("Podcasts to finish").let { p -> items.filter { it.type == ContentType.PODCAST }.take(4).forEach { lib.addToPlaylist(p, it.toPlayItem()) } }
    lib.createPlaylist("Empty for later")
    lib.db.playlists().insert(Playlist(name = "Synced starters", createdAtMillis = now, remoteSource = "fake-channel", remoteId = "starters", syncedAtMillis = now)).let { p ->
        lib.db.playlists().insertEntries(listOf(4, 12, 20).mapIndexed { i, n -> items[n].let { f -> PlaylistEntry(p, f.source, f.itemId, f.type, f.title, f.url, f.creatorId, f.creatorName, f.thumbnail, f.durationSeconds, i, now) } })
    }
    // history: finished, partial and a podcast
    items.take(6).forEachIndexed { i, f ->
        val dur = (f.durationSeconds ?: 600) * 1000
        db.history().upsert(HistoryEntry(f.source, f.itemId, f.type, f.title, f.url, f.creatorId, f.creatorName, f.thumbnail,
            if (i % 2 == 0) dur else dur / 3, dur, now - i * 5 * h, finished = i % 2 == 0))
    }
    items.drop(6).take(4).forEachIndexed { i, f -> db.history().upsert(HistoryEntry(f.source, f.itemId, f.type, f.title, f.url, f.creatorId, f.creatorName, f.thumbnail, 120_000, 900_000, now - (30 + i * 20) * h)) }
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
