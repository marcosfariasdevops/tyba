package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** docs/library.md: a comic's volumes are a shelf of covers; the chosen volume's chapters are listed under it. */
@OptIn(ExperimentalTestApi::class)
class ComicVolumesTest : UiTest() {
    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private val code = """
const ch = (v, n) => ({ id: "c" + v + "-" + n, type: "comic", title: "Ch " + v + "-" + n, url: "https://c.test/" + v + "/" + n,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v" + v, section: v, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sectionLabel: "volume", sections: [
    { id: "v1", title: "Volume 1", number: 1, entryCount: 2 },
    { id: "v2", title: "Volume 2", number: 2, entryCount: 3 } ] }; },
  async section(seriesId, sectionId) { return sectionId === "v1" ? { items: [ch(1, 1), ch(1, 2)] } : { items: [ch(2, 3), ch(2, 4), ch(2, 5)] }; } };"""

    private val db = testDatabase()

    private fun seededGraph(): TestGraph {
        val lib = testGraph(db)
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test")) }
        return lib
    }

    private fun read(v: Int, n: Int, finished: Boolean) = runBlocking {
        db.history().upsert(HistoryEntry("c.ext", "c$v-$n", ContentType.COMIC, "Ch $v-$n", "https://c.test/$v/$n", lastWatchedAtMillis = n.toLong(), finished = finished, entry = EntryRef("m", "Manga", "v$v", v, n.toDouble())))
    }

    @Test fun theShelfListsTheVolumesAndPickingOneListsItsChapters() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Ch 1-2", substring = true), 5_000)
        onNodeWithTag("volume-v1").assertIsSelected()
        onNodeWithTag("volume-v2").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Ch 2-5", substring = true), 5_000)
        onNodeWithTag("volume-v2").assertIsSelected()
    }

    @Test fun itOpensOnTheVolumeBeingReadAndCountsWhatIsRead() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        read(2, 3, finished = true)
        read(2, 4, finished = false)
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Ch 2-4", substring = true), 5_000)
        onNodeWithTag("volume-v2").assertIsSelected()
        waitUntilAtLeastOneExists(hasText("1 of 3"), 5_000)
    }

    // why: docs/ui.md, a wide page has the header beside one column of the shelf and its chapters, never a third pane
    @Test fun onAWidePageTheHeaderIsBesideTheShelfAndItsChapters() = runComposeUiTest(1300, 900) {
        val lib = seededGraph()
        setContent { TestHost(lib, shell = testShell(rail = true, large = true)) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Ch 1-1", substring = true), 5_000)
        val header = onNodeWithTag("series-header-pane").getBoundsInRoot()
        val shelf = onNodeWithTag("volume-shelf").getBoundsInRoot()
        val chapter = onNode(hasContentDescription("Ch 1-1", substring = true)).getBoundsInRoot()
        assertTrue(shelf.right <= header.left && chapter.right <= header.left, "header $header shelf $shelf chapter $chapter")
        assertTrue(chapter.top >= shelf.bottom, "shelf $shelf chapter $chapter")
    }

    @Test fun belowAnExpandedPageEverythingIsOneColumn() = runComposeUiTest(700, 2000) {
        val lib = seededGraph()
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Ch 1-1", substring = true), 5_000)
        onNodeWithTag("series-header-pane").assertDoesNotExist()
        assertTrue(onNodeWithTag("volume-shelf").getBoundsInRoot().top >= onNodeWithTag("detail-header").getBoundsInRoot().bottom)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.openShelf() {
        val lib = seededGraph()
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Ch 1-2", substring = true), 5_000)
    }

    @Test fun theSelectedOutlineIsCentredOnTheCover() = runComposeUiTest(420, 2000) {
        openShelf()
        val c = onNodeWithTag("volume-cover-v1", useUnmergedTree = true).getBoundsInRoot()
        val o = onNodeWithTag("volume-outline-v1", useUnmergedTree = true).getBoundsInRoot()
        listOf(c.left to o.left, c.top to o.top, c.right to o.right, c.bottom to o.bottom).forEach { (x, y) -> assertTrue(abs(x.value - y.value) <= 0.5f, "cover $c outline $o") }
    }

    @Test fun rightClickOnAVolumeOffersViewCover() = runComposeUiTest(420, 2000) {
        openShelf()
        onNodeWithTag("volume-v2").performMouseInput { rightClick() }
        onNodeWithTag("volume-view-cover").assertExists().performClick()
        waitUntilAtLeastOneExists(hasTestTag("cover-viewer"), 5_000)
        onNodeWithTag("volume-v1").assertIsSelected()
    }

    @Test fun aVolumeCoverViewerHasNoChangeButton() = runComposeUiTest(420, 2000) {
        openShelf()
        onNodeWithTag("volume-v2").performMouseInput { rightClick() }
        onNodeWithTag("volume-view-cover").performClick()
        waitUntilAtLeastOneExists(hasTestTag("cover-viewer"), 5_000)
        onAllNodesWithText("Change cover", substring = true).assertCountEquals(0)
    }

    @Test fun longPressOnAVolumeOffersViewCover() = runComposeUiTest(420, 2000) {
        openShelf()
        onNodeWithTag("volume-v2").performTouchInput { longClick() }
        onNodeWithTag("volume-view-cover").assertExists()
    }
}
