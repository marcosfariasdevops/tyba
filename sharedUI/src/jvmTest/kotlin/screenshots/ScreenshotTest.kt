package io.gitlab.marcosfariasdev.tyba.sharedui.screenshots

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.request.ImageRequest
import com.github.takahirom.roborazzi.RoborazziOptions
import io.github.takahirom.roborazzi.captureRoboImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_changelog
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_browse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.testing.Scenario
import io.gitlab.marcosfariasdev.tyba.testing.Showcase
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.Thumbs
import io.gitlab.marcosfariasdev.tyba.testing.plus
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.jetbrains.compose.resources.getString
import java.io.File
import java.nio.file.Files
import kotlin.test.Test

private const val NOW = 1_760_000_000_000L

private enum class Width(val label: String, val dp: Int, val height: Int, val desktop: Boolean) {
    COMPACT("compact", 411, 891, false),
    MEDIUM("medium", 840, 1100, false),
    EXPANDED("expanded", 1440, 900, true),
}

// why: ADR 0015 goldens in src/jvmTest/screenshots/golden; `./gradlew :sharedUI:verifyScreenshots` compares, `:sharedUI:recordScreenshots` rewrites.
@OptIn(ExperimentalTestApi::class)
class ScreenshotTest {
    private val golden = File(checkNotNull(System.getProperty("screenshots.dir")) { "run through :sharedUI:verifyScreenshots" })
    private val work = Files.createTempDirectory("screenshots").toFile()

    // why: a thumbnail that a request decoded at its own size, and not from the warmed cache, differs in the anti-aliased edges of a few cards; a moved or missing element changes far more than 1% of the pixels
    private val tolerance = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f))

    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.open(label: String, description: Boolean = false) {
        val matcher = if (description) hasContentDescription(label) else hasText(label)
        onAllNodes(matcher and hasClickAction()).onFirst().performClick()
        waitForIdle()
    }

    // why: decodes every thumbnail into the loader's memory cache, whose hits draw at once and without the cross-fade
    @OptIn(DelicateCoilApi::class)
    private fun warmThumbnails(thumbs: Thumbs) = runBlocking {
        val loader = SingletonImageLoader.get(PlatformContext.INSTANCE)
        (0 until 8).flatMap { listOf(thumbs.thumb(it), thumbs.square(it)) }.forEach { loader.execute(ImageRequest.Builder(PlatformContext.INSTANCE).data(it).build()) }
    }

    private var focus: FocusManager? = null

    // why: thumbnails load on IO threads and then cross-fade on the real clock, and a frame still waiting for an image looks settled, so a
    // screen is taken only after a floor of real time and then once eight frames in a row are the same.
    private fun ComposeUiTest.settle(what: String = "") {
        var last = 0
        var same = 0
        val floor = System.nanoTime() + 1_000_000_000L
        val end = System.nanoTime() + 12_000_000_000L
        while ((same < 8 || System.nanoTime() < floor) && System.nanoTime() < end) {
            Thread.sleep(100)
            // why: a focused search field blinks its caret on the animation clock, so no two frames match
            runOnUiThread { focus?.clearFocus(force = true) }
            mainClock.advanceTimeBy(300)
            waitForIdle()
            val img = onAllNodes(isRoot()).onFirst().captureToImage()
            val pixels = IntArray(img.width * img.height).also { img.readPixels(it) }
            val sig = pixels.contentHashCode()
            if (sig == last) same++ else same = 0
            last = sig
        }
        check(same >= 8) { "the screen $what never stopped changing" }
    }

    private fun shot(width: Width, dark: Boolean, name: String, extra: ((Thumbs) -> Scenario)? = null, dp: Int = width.dp, steps: ComposeUiTest.() -> Unit = {}) {
        val thumbs = Thumbs(File(work, "thumbs"))
        val showcase = Showcase(thumbs, now = NOW)
        val fixture = testFixture(testDatabase()) { d, _ -> TestGraph(d, clock = { NOW }, cacheDir = work.toOkioPath()) }
        runBlocking {
            fixture.seed(showcase.subscriptions + showcase.feed + showcase.playlists + showcase.history + (extra?.invoke(thumbs) ?: Scenario { }))
            fixture.graph.prefs.set(ThemePalettePref, ThemePalette.TYBA)
            fixture.graph.prefs.set(ThemeModePref, if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
        }
        runDesktopComposeUiTest(dp, width.height) {
            val graph: TestGraph = fixture.graph
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    focus = LocalFocusManager.current
                    TestApp(graph, testPlayerUi(graph), desktop = if (width.desktop) DesktopUi() else null)
                }
            }
            waitForIdle()
            warmThumbnails(thumbs)
            steps()
            settle("$name ${width.label} dark=$dark")
            onAllNodes(isRoot()).onFirst().captureRoboImage(File(golden, "${width.label}-${if (dark) "dark" else "light"}-$name.png").path, tolerance)
        }
        runBlocking { fixture.close() }
    }

    private fun every(name: String, steps: ComposeUiTest.() -> Unit = {}) = Width.entries.forEach { w -> listOf(false, true).forEach { shot(w, it, name, steps = steps) } }

    @Test fun feed() = every("feed")

    // why: the Feed's highlights row (docs/ui.md) needs drowned subscriptions, and the start-up round rewrites every upload gap from the items, so each channel
    // here has items at the cadence its gap says: two hourly channels bury a weekly one, and a comic series is drowned by its volume alone
    private fun drowned(thumbs: Thumbs) = Scenario { f ->
        val hour = 3_600_000L
        val day = 24 * hour
        fun item(creator: String, name: String, type: ContentType, n: Int, at: Long, thumb: String) = FeedItem("fake-tube", "$creator-$n", creator, name, type, "$name $n", "https://example.com/fake-tube/$creator/$n", thumb, publishedAtMillis = at, fetchedAtMillis = at)
        f.db.subscriptions().insertIgnore(
            listOf(
                Subscription("fake-tube", "hl-busy-1", "Daily Build Log", addedAtMillis = NOW - 30 * day, lastRefreshMillis = NOW - hour, uploadGapMillis = hour),
                Subscription("fake-tube", "hl-busy-2", "Hourly Shorts Digest", addedAtMillis = NOW - 30 * day, lastRefreshMillis = NOW - hour, uploadGapMillis = hour),
                Subscription("fake-tube", "hl-weekly", "Weekly Workshop", addedAtMillis = NOW - 30 * day, lastRefreshMillis = NOW - hour, uploadGapMillis = 7 * day),
                Subscription("fake-tube", "hl-comic", "Lantern Street", addedAtMillis = NOW - 30 * day, lastRefreshMillis = NOW - hour, uploadGapMillis = 30 * day, kind = SubscriptionKind.SERIES),
            ),
        )
        f.db.feed().upsertAll(
            (0 until 24).flatMap { h -> listOf(item("hl-busy-1", "Daily Build Log", ContentType.VIDEO, h, NOW - (h + 1) * hour, thumbs.thumb(h)), item("hl-busy-2", "Hourly Shorts Digest", ContentType.VIDEO, h, NOW - (h + 1) * hour, thumbs.thumb(h + 3))) } +
                (0 until 4).map { k -> item("hl-weekly", "Weekly Workshop", ContentType.VIDEO, k, NOW - 2 * day - k * 7 * day, thumbs.thumb(k + 1)) } +
                (0 until 3).map { k -> item("hl-comic", "Lantern Street", ContentType.COMIC, k, NOW - 3 * day - k * 30 * day, thumbs.thumb(k + 4)) },
        )
    }

    @Test fun feedHighlights() = Width.entries.forEach { w ->
        listOf(false, true).forEach { dark ->
            // why: the medium shots are 840 dp wide, which is already the expanded width class, so the medium shot here is 700 dp, inside the medium class
            shot(w, dark, "feed-highlights", ::drowned, if (w == Width.MEDIUM) 700 else w.dp) {
                // why: the row waits for the start-up round to end and for the unseen items to be read; the expanded window shows none
                if (w != Width.EXPANDED) waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("feed-highlights").fetchSemanticsNodes().isNotEmpty() }
            }
        }
    }

    @Test fun library() = every("library") { open(s(Res.string.nav_library)) }

    @Test fun browse() = every("browse") { open(s(Res.string.nav_browse)) }

    @Test fun subscriptions() = every("subscriptions") { open(s(Res.string.nav_subscriptions), description = true) }

    @Test fun settings() = every("settings") { open(s(Res.string.nav_settings)) }

    @Test fun changelog() = every("settings-changelog") {
        open(s(Res.string.nav_settings))
        // why: About is the last category, below the fold of the overview and the side list
        onAllNodes(hasText(s(Res.string.about_title)) and hasClickAction()).onFirst().performScrollTo().performClick()
        waitForIdle()
        open(s(Res.string.about_changelog))
    }
}
