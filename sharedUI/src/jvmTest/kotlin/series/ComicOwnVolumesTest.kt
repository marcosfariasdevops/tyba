package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.sectionOf
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_empty_chapter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SRC = "c.ext"

/** docs/library.md: a comic whose source has no volumes still gets a shelf (blocks or numbered volumes), and the user can make their own volumes. */
@OptIn(ExperimentalTestApi::class)
class ComicOwnVolumesTest {
    private val db = testDatabase()

    // why: one section that pages its chapters 10 at a time, so the page must walk every cursor to know them all; no artwork URLs (see ComicVolumesTest)
    private fun code(count: Int, sectionOf: String) = """
const pad = (n) => (n < 10 ? "0" : "") + n;
const sectionOf = (n) => $sectionOf;
const ch = (n) => ({ id: "c" + n, type: "comic", title: "Ch " + pad(n), url: "https://c.test/" + n,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "all", section: sectionOf(n), number: sectionOf(n) === null && n > $count - 3 ? null : n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sections: [ { id: "all", title: "All", entryCount: $count } ] }; },
  async section(seriesId, sectionId, cursor) {
    const from = cursor ? Number(cursor) : 1;
    const to = Math.min(from + 9, $count);
    const items = [];
    for (let n = from; n <= to; n++) items.push(ch(n));
    return to < $count ? { items, nextCursor: String(to + 1) } : { items };
  },
  async pages(itemId) { return { images: [{ url: "https://c.test/" + itemId + "/1.png" }] }; } };"""

    private fun seededGraph(count: Int = 25, sectionOf: String = "null"): TestGraph {
        val lib = testGraph(db)
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code(count, sectionOf).encodeToByteArray()), approved = setOf("c.test")) }
        return lib
    }

    private fun ComposeUiTest.open(lib: TestGraph) {
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute(SRC, "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "m")) }) } }
    }

    private fun chapter(n: Int) = hasContentDescription("Ch " + n.toString().padStart(2, '0'), substring = true)
    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)
    private fun ComposeUiTest.hasNo(m: SemanticsMatcher) = onAllNodes(m).fetchSemanticsNodes().isEmpty()
    private fun customs(lib: TestGraph) = runBlocking { lib.seriesRepository.customVolumes(SRC, "m").first() }

    private fun ComposeUiTest.saveNewVolume(title: String, from: String? = null, to: String? = null) {
        waitFor(hasTestTag("volume-title"))
        onNodeWithTag("volume-title").performTextInput(title)
        from?.let { onNodeWithTag("volume-from").performTextInput(it) }
        to?.let { onNodeWithTag("volume-to").performTextInput(it) }
        onNode(hasText("Save") and hasClickAction()).performClick()
    }

    @Test fun oneSectionWithoutVolumeNumbersShelvesBlocksOfTenChapters() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        waitFor(hasTestTag("volume-block:3"))
        onNodeWithTag("volume-block:1").assertIsSelected()
        assertTrue(hasNo(hasTestTag("volume-block:4")), "25 chapters in blocks of 10 are three blocks")
        waitFor(hasText("1–10", substring = true))
        waitFor(chapter(10))
        assertTrue(hasNo(chapter(11)))
    }

    @Test fun choosingABlockListsOnlyItsChapters() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        waitFor(hasTestTag("volume-block:3"))
        onNodeWithTag("volume-block:3").performClick()
        waitFor(chapter(25))
        onNodeWithTag("volume-block:3").assertIsSelected()
        waitFor(chapter(21))
        assertTrue(hasNo(chapter(20)))
    }

    @Test fun aSingleBlockIsVolumeOneOnAShelfOfOne() = runComposeUiTest(420, 2000) {
        open(seededGraph(count = 8))
        waitFor(chapter(8))
        // why: the fixture gives its last three chapters no number
        waitFor(hasText("Ch. 1–5 · 8 chapters"))
        waitFor(hasTestTag("volume-block:1") and hasText("Volume 1"))
        waitFor(hasTestTag("volume-new"))
        onNode(hasContentDescription("Volume options")).performClick()
        waitFor(hasText("Download volume"))
    }

    @Test fun aWorkWithNoChaptersKeepsTheEmptyState() = runComposeUiTest(420, 2000) {
        open(seededGraph(count = 0))
        waitFor(hasText(runBlocking { getString(CoreRes.string.series_empty_chapter) }))
        assertTrue(hasNo(hasTestTag("volume-shelf")))
    }

    @Test fun oneVolumeOnAWidePageIsTheMainPane() = runComposeUiTest(1300, 900) {
        val lib = seededGraph(count = 8)
        setContent { TestHost(lib, shell = testShell(rail = true, large = true)) { SeriesScreen(SeriesRoute(SRC, "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "m")) }) } }
        waitFor(chapter(1) and hasAnyAncestor(hasTestTag("series-main-pane")))
        onNodeWithTag("series-header-pane").assertExists()
    }

    @Test fun theShelfEndsWithANewVolumeTile() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        waitFor(hasTestTag("volume-block:3"))
        waitFor(hasTestTag("volume-new"))
    }

    @Test fun newVolumeIsInThePageMenu() = runComposeUiTest(420, 2000) {
        open(seededGraph(count = 8))
        waitFor(chapter(8))
        onNode(hasContentDescription("More options")).performClick()
        // why: the shelf's last tile says it too
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("New volume") and hasClickAction()).fetchSemanticsNodes().size == 2 }
    }

    @Test fun savingANewVolumeWithARangeSplitsTheSeriesAndChoosesIt() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        open(lib)
        waitFor(hasTestTag("volume-block:3"))
        waitFor(hasTestTag("volume-new"))
        onNodeWithTag("volume-new").performClick()
        saveNewVolume("Arc A", "1", "12")
        waitFor(hasTestTag("volume-loose"))
        val arc = customs(lib).single()
        assertEquals("Arc A", arc.title)
        assertEquals(1.0, arc.fromNumber)
        assertEquals(12.0, arc.toNumber)
        waitFor(hasTestTag("volume-custom:" + arc.id))
        onNodeWithTag("volume-custom:" + arc.id).assertIsSelected()
        waitFor(chapter(12))
        assertTrue(hasNo(chapter(13)))
        waitFor(hasText("Other chapters"))
        onNodeWithTag("volume-loose").performClick()
        waitFor(chapter(13))
        waitFor(chapter(25))
        assertTrue(hasNo(chapter(12)))
    }

    @Test fun theVolumeMenuOfAnOwnVolumeOffersRenameChangeCoverAndDelete() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        waitFor(hasText("13 chapters"))
        waitFor(hasContentDescription("Volume options"))
        onNode(hasContentDescription("Volume options")).performClick()
        waitFor(hasText("Rename"))
        waitFor(hasText("Change chapters"))
        waitFor(hasText("Change cover"))
        waitFor(hasText("Delete volume"))
        waitFor(hasText("New volume"))
    }

    @Test fun anOwnVolumeIsTurnedAroundInTheOrderThePersonGaveIt() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        val arc = customs(lib).single()
        waitFor(hasTestTag("volume-loose"))
        onNodeWithTag("volume-custom:" + arc.id).performClick()
        waitFor(chapter(12))
        onNodeWithTag("volume-sort").performClick()
        waitFor(hasTestTag("entry-newest") and hasText("Reversed"))
        onNodeWithTag("entry-newest").performClick()
        onNodeWithTag("volume-loose").performClick()
        waitFor(chapter(13))
        onNodeWithTag("volume-sort").performClick()
        waitFor(hasTestTag("entry-newest") and hasText("Newest first"))
    }

    // why: docs/library.md, a right click or a long press on a volume opens its whole menu, the one its three-dots button opens, not only View cover
    private fun ComposeUiTest.assertFullMenuOf(lib: TestGraph, gesture: (String) -> Unit) {
        val arc = customs(lib).single()
        waitFor(hasTestTag("volume-loose"))
        // why: wait until every cursor page has landed so the shelf does not recompose mid-gesture and drop the press
        waitFor(hasText("13 chapters"))
        onNodeWithTag("volume-loose").performClick()
        waitFor(chapter(13))
        waitForIdle()
        gesture("volume-custom:" + arc.id)
        listOf("volume-view-cover", "volume-rename", "volume-change-entries", "volume-change-cover", "volume-delete", "volume-organize", "volume-menu-new").forEach { waitFor(hasTestTag(it)) }
        onNodeWithTag("volume-rename").performClick()
        waitFor(hasTestTag("volume-title"))
        onNodeWithTag("volume-title").assertTextContains("Arc A")
    }

    @Test fun rightClickOnAVolumeOpensItsFullMenu() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        assertFullMenuOf(lib) { tag -> onNodeWithTag(tag).performMouseInput { rightClick() } }
    }

    @Test fun longPressOnAVolumeOpensItsFullMenu() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        assertFullMenuOf(lib) { tag -> onNodeWithTag(tag).performTouchInput { longClick() } }
    }

    @Test fun changeChaptersOpensTheSameDialogPrefilledAsEditVolume() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        waitFor(hasText("13 chapters"))
        waitFor(hasContentDescription("Volume options"))
        onNode(hasContentDescription("Volume options")).performClick()
        waitFor(hasText("Change chapters"))
        onNode(hasText("Change chapters")).performClick()
        waitFor(hasText("Edit volume"))
        waitFor(hasTestTag("volume-title") and hasText("Arc A"))
    }

    @Test fun restoreSourceVolumesAsksThenClearsTheOwnVolumes() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        waitFor(hasText("13 chapters"))
        waitFor(hasContentDescription("More options"))
        onNode(hasContentDescription("More options")).performClick()
        waitFor(hasText("Restore source volumes"))
        onNode(hasText("Restore source volumes")).performClick()
        waitFor(hasText("Restore") and hasClickAction())
        assertEquals(1, customs(lib).size, "nothing is cleared before the confirmation")
        onNode(hasText("Restore") and hasClickAction()).performClick()
        waitFor(hasTestTag("volume-block:3"))
        assertTrue(customs(lib).isEmpty())
    }

    @Test fun withoutOwnVolumesThePageMenuHasNoRestore() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        waitFor(hasTestTag("volume-block:3"))
        onNode(hasContentDescription("More options")).performClick()
        waitFor(hasText("New volume"))
        assertTrue(hasNo(hasText("Restore source volumes")))
    }

    @Test fun aLongPressStartsSelectionAndTapsToggleRows() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        // why: the series page walks every cursor first; a row that is replaced while it loads drops the press
        waitFor(hasTestTag("volume-block:3"))
        waitFor(chapter(2))
        waitForIdle()
        onNode(chapter(2)).performTouchInput { longClick() }
        waitFor(hasTestTag("chapter-selection"))
        waitFor(hasText("1 selected"))
        onNode(chapter(2)).assertIsSelected()
        onNode(chapter(3)).performClick()
        waitFor(hasText("2 selected"))
        onNode(chapter(3)).assertIsSelected()
        onNode(hasContentDescription("Clear selection")).performClick()
        waitUntilDoesNotExist(hasTestTag("chapter-selection"), 10_000)
    }

    @Test fun movingSelectedChaptersToAnOwnVolumeCallsMoveAndEndsSelection() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        val arc = runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 3.0) }
        open(lib)
        waitFor(hasTestTag("volume-custom:" + arc.id))
        // why: wait until every cursor page has landed so the row does not recompose mid-gesture and drop the long press
        waitFor(hasText("22 chapters"))
        onNodeWithTag("volume-loose").performClick()
        waitFor(chapter(5))
        waitForIdle()
        onNode(chapter(5)).performTouchInput { longClick() }
        waitFor(hasTestTag("chapter-selection"))
        waitFor(hasContentDescription("Move to volume") and hasClickAction())
        onNode(hasContentDescription("Move to volume") and hasClickAction()).performClick()
        waitFor(hasText("Arc A") and hasClickAction())
        onNode(hasText("Arc A") and hasClickAction()).performClick()
        waitUntilDoesNotExist(hasTestTag("chapter-selection"), 10_000)
        assertTrue("c5" in customs(lib).single().itemIds)
    }

    @Test fun movingFromABlockToANewVolumeCreatesAnOwnVolumeHoldingTheSelection() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        open(lib)
        waitFor(hasTestTag("volume-block:3"))
        waitFor(chapter(2))
        waitForIdle()
        onNode(chapter(2)).performTouchInput { longClick() }
        waitFor(hasTestTag("chapter-selection"))
        onNode(chapter(3)).performClick()
        waitFor(hasContentDescription("Move to volume") and hasClickAction())
        onNode(hasContentDescription("Move to volume") and hasClickAction()).performClick()
        waitFor(hasText("New volume") and hasClickAction())
        onNode(hasText("New volume") and hasClickAction()).performClick()
        saveNewVolume("Picks")
        waitUntilDoesNotExist(hasTestTag("chapter-selection"), 10_000)
        val picks = customs(lib).single()
        assertEquals("Picks", picks.title)
        assertEquals(setOf("c2", "c3"), picks.itemIds.toSet())
    }

    @Test fun downloadVolumeOnAnOwnVolumeQueuesItsChapters() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 4.0) }
        open(lib)
        waitFor(hasText("21 chapters"))
        waitFor(chapter(4))
        onNode(hasContentDescription("Volume options")).performClick()
        waitFor(hasText("Download volume") and hasClickAction())
        onNode(hasText("Download volume") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 30_000) { runBlocking { db.downloads().list().size } >= 4 }
        assertEquals((1..4).map { "c" + it }.toSet(), runBlocking { db.downloads().list() }.map { it.itemId }.toSet())
    }
}
