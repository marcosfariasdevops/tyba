package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionHistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/** docs/ui.md: a card of History's grid that stands for an entry's work draws the work's custom cover, else its poster, and the entry's own image only without either. */
@OptIn(ExperimentalTestApi::class, DelicateCoilApi::class)
class HistoryArtTest : UiTest() {
    // why: the loader is process-wide, and one an earlier test left behind may refuse the poster
    @BeforeTest fun ownLoader() = SingletonImageLoader.setUnsafe { ImageLoader.Builder(it).build() }

    @AfterTest fun resetLoader() = SingletonImageLoader.reset()

    private fun png(rgb: Int): ByteArray {
        val image = BufferedImage(40, 60, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until 40) for (y in 0 until 60) image.setRGB(x, y, rgb)
        return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }

    private fun posterFile(): String = "file://" + Files.createTempFile("poster", ".png").toFile().apply { deleteOnExit() }.also { it.writeBytes(png(BLUE)) }.absolutePath

    private fun ComposeUiTest.show(prepare: suspend (TestGraph) -> Unit): TestGraph {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(LayoutScreen.HISTORY.pref, FeedDensity.AUTO)
            graph.db.history().upsert(HistoryEntry("s", "e", ContentType.VIDEO, "The long way back", "u", lastWatchedAtMillis = 1, entry = EntryRef("w", "Moon Saga", null, 1, 7.0)))
            graph.artwork.setPinnedThumbnail("s", "e", null, png(RED))
            prepare(graph)
        }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { HistoryScreen({}, 800.dp, SectionBar("History", null), sectionHistoryViewModel(graph)) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("card-thumb", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        return graph
    }

    private fun ComposeUiTest.awaitCover(wanted: (Color) -> Boolean) = waitUntil(timeoutMillis = 10_000) {
        wanted(onNodeWithTag("card-thumb", useUnmergedTree = true).captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2] })
    }

    @Test fun theWorksCustomCoverGoesBeforeItsPosterAndTheEntrysPinnedImage() = runComposeUiTest(800, 800) {
        show {
            it.db.subscriptions().upsert(Subscription("s", "w", "Moon Saga", avatar = posterFile()))
            it.artwork.setCustomCover("s", "w", png(GREEN))
        }
        awaitCover { it.green > it.red + 0.2f && it.green > it.blue + 0.2f }
    }

    @Test fun theWorksPosterGoesBeforeTheEntrysPinnedImage() = runComposeUiTest(800, 800) {
        show { it.db.subscriptions().upsert(Subscription("s", "w", "Moon Saga", avatar = posterFile())) }
        awaitCover { it.blue > it.red + 0.2f }
    }

    @Test fun aCoverChangedOrResetWhileTheCardIsOnScreenShowsAtOnce() = runComposeUiTest(800, 800) {
        val graph = show {
            it.db.subscriptions().upsert(Subscription("s", "w", "Moon Saga", avatar = posterFile()))
            it.artwork.setCustomCover("s", "w", png(GREEN))
        }
        awaitCover { it.green > it.red + 0.2f && it.green > it.blue + 0.2f }
        runBlocking { graph.artwork.setCustomCover("s", "w", png(RED)) }
        awaitCover { it.red > it.green + 0.2f && it.red > it.blue + 0.2f }
        runBlocking { graph.artwork.resetCustomCover("s", "w") }
        awaitCover { it.blue > it.red + 0.2f }
    }

    @Test fun withoutArtworkOfTheWorkTheEntrysPinnedImageStays() = runComposeUiTest(800, 800) {
        show {}
        awaitCover { it.red > it.blue + 0.2f }
    }

    private companion object {
        const val RED = 0xB01010
        const val GREEN = 0x10B010
        const val BLUE = 0x1010B0
    }
}
