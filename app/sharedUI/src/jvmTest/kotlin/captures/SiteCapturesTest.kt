package io.gitlab.marcosfariasdev.tyba.sharedui.captures

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import io.github.takahirom.roborazzi.captureRoboImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.declineArchiveOffer
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_library
import io.gitlab.marcosfariasdev.tyba.sharedui.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.screenshots.settle
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

private const val NOW = 1_760_000_000_000L

// why: the page shows the captures at half their size, so they stay sharp on a dense screen
private const val DENSITY = 2

/** Records the app's screens for the home page and the README (docs/site.md), in the JVM's language: `./gradlew :app:sharedUI:recordCaptures`. */
@OptIn(ExperimentalTestApi::class)
class SiteCapturesTest {
    private val language = Locale.getDefault().language
    private val output = File(checkNotNull(System.getProperty("captures.dir")) { "run through :app:sharedUI:recordCaptures" })
    private val work = Files.createTempDirectory("captures").toFile()

    // why: the app opens local images only from its own folders
    private val covers = File(work, "covers").also { File(checkNotNull(System.getProperty("captures.covers")), language).copyRecursively(it) }
    private val library = SiteLibrary(language, covers, NOW)

    @Test fun feed() = computer("feed")

    @Test fun feedPhone() = phone("feed-phone")

    @Test fun serialPhone() = phone("phone") { openWork(library.serial, library.serialEntry) }

    @Test fun work() = computer("work") { openWork(library.comic, library.comicEntry) }

    @Test fun workPhone() = phone("work-phone") { openWork(library.comic, library.comicEntry) }

    @Test fun network() = phone("network") {
        click(hasText(s(CoreRes.string.nav_settings)))
        click(hasText(s(SettingsCategory.NETWORK.title)), scroll = true)
    }

    private fun s(text: StringResource) = runBlocking { getString(text) }

    private fun ComposeUiTest.click(what: SemanticsMatcher, scroll: Boolean = false) {
        val target = what and hasClickAction()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(target).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(target).onFirst().apply { if (scroll) performScrollTo() }.performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.openWork(title: String, entry: String) {
        click(hasText(s(Res.string.nav_library)))
        // why: a phone's Library opens on its tiles, with every saved work behind the first one
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasTestTag("library-tile-WORKS") or hasTestTag("tracked-card")).fetchSemanticsNodes().isNotEmpty() }
        if (onAllNodes(hasTestTag("library-tile-WORKS")).fetchSemanticsNodes().isNotEmpty()) click(hasTestTag("library-tile-WORKS"))
        click(hasTestTag("tracked-card") and hasContentDescription(title), scroll = true)
        // why: a work the app could not load draws an error, which must fail here and never reach the page
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasContentDescription(entry, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun computer(name: String, steps: ComposeUiTest.() -> Unit = {}) = capture(name, 1440, 900, DesktopUi(), steps)

    private fun phone(name: String, steps: ComposeUiTest.() -> Unit = {}) = capture(name, 411, 891, null, steps)

    // why: an image the memory cache holds draws at once, and one the app refuses to load fails here instead of leaving a gap in the capture
    private fun warmCovers() = runBlocking {
        val loader = SingletonImageLoader.get(PlatformContext.INSTANCE)
        for (file in checkNotNull(covers.listFiles())) {
            val result = loader.execute(ImageRequest.Builder(PlatformContext.INSTANCE).data("file://${file.absolutePath}").build())
            if (result is ErrorResult) throw result.throwable
        }
    }

    private fun capture(name: String, width: Int, height: Int, desktop: DesktopUi?, steps: ComposeUiTest.() -> Unit) {
        val fixture = testFixture(testDatabase()) { db, _ -> TestGraph(db, clock = { NOW }, cacheDir = work.toOkioPath()) }
        runBlocking {
            library.seed(fixture.graph)
            fixture.graph.prefs.set(ThemePalettePref, ThemePalette.TYBA)
            fixture.graph.prefs.set(ThemeModePref, ThemeMode.DARK)
            fixture.graph.prefs.declineArchiveOffer()
        }
        runDesktopComposeUiTest(width * DENSITY, height * DENSITY) {
            val graph: TestGraph = fixture.graph
            var focus: FocusManager? = null
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(DENSITY.toFloat())) {
                    focus = LocalFocusManager.current
                    TestApp(graph, testPlayerUi(graph), desktop = desktop)
                }
            }
            waitForIdle()
            warmCovers()
            steps()
            // why: the pointer stays where the last click was, and would show what comes under it as hovered
            onAllNodes(isRoot()).onFirst().performMouseInput { moveTo(Offset.Zero) }
            settle(name, 90.seconds) { focus?.clearFocus(force = true) }
            onAllNodes(isRoot()).onFirst().captureRoboImage(File(output, "$name-$language.png").path)
        }
        runBlocking { fixture.close() }
    }
}
