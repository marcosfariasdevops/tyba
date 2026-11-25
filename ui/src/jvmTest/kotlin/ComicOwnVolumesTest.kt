package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.core.extension.installUnsigned
import io.gitlab.marcosfariasdev.tyba.core.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.VolumeBlockPref
import io.gitlab.marcosfariasdev.tyba.core.library.addCustomVolume
import io.gitlab.marcosfariasdev.tyba.core.library.customVolumes
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SRC = "c.ext"

/** ADR 0088: a comic whose source has no volumes still gets a shelf (blocks or numbered volumes), and the user can make their own volumes. */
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

    private fun library(count: Int = 25, sectionOf: String = "null"): Library {
        val lib = testLibrary(db)
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"1.26.0","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking { lib.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code(count, sectionOf).encodeToByteArray()), approved = setOf("c.test")) }
        return lib
    }

    private fun ComposeUiTest.open(lib: Library) {
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(lib, SeriesRoute(SRC, "m"), onBack = {}) } }
    }

    private fun chapter(n: Int) = hasContentDescription("Ch " + n.toString().padStart(2, '0'), substring = true)
    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)
    private fun ComposeUiTest.hasNo(m: SemanticsMatcher) = onAllNodes(m).fetchSemanticsNodes().isEmpty()
    private fun customs(lib: Library) = runBlocking { lib.customVolumes(SRC, "m").first() }

    private fun ComposeUiTest.saveNewVolume(title: String, from: String? = null, to: String? = null) {
        waitFor(hasTestTag("volume-title"))
        onNodeWithTag("volume-title").performTextInput(title)
        from?.let { onNodeWithTag("volume-from").performTextInput(it) }
        to?.let { onNodeWithTag("volume-to").performTextInput(it) }
        onNode(hasText("Save") and hasClickAction()).performClick()
    }

    @Test fun oneSectionWithoutVolumeNumbersShelvesBlocksOfTenChapters() = runDesktopComposeUiTest(420, 2000) {
        open(library())
        waitFor(hasTestTag("volume-block:3"))
        onNodeWithTag("volume-block:1").assertIsSelected()
        assertTrue(hasNo(hasTestTag("volume-block:4")), "25 chapters in blocks of 10 are three blocks")
        waitFor(hasText("1–10", substring = true))
        waitFor(chapter(10))
        assertTrue(hasNo(chapter(11)))
    }

    @Test fun choosingABlockListsOnlyItsChapters() = runDesktopComposeUiTest(420, 2000) {
        open(library())
        waitFor(hasTestTag("volume-block:3"))
        onNodeWithTag("volume-block:3").performClick()
        waitFor(chapter(25))
        onNodeWithTag("volume-block:3").assertIsSelected()
        waitFor(chapter(21))
        assertTrue(hasNo(chapter(20)))
    }

    @Test fun theBlockSizeIsTheChaptersPerGroupPref() = runDesktopComposeUiTest(420, 2000) {
        val lib = library()
        runBlocking { lib.set(VolumeBlockPref, 5) }
        open(lib)
        waitFor(hasTestTag("volume-block:5"))
        assertTrue(hasNo(hasTestTag("volume-block:6")))
    }

    @Test fun chaptersWithVolumeNumbersShelveNumberedVolumesAndTheRestAreOtherChapters() = runDesktopComposeUiTest(420, 2000) {
        // why: chapters 1-6 are volume 1, 7-12 volume 2, the last three have no volume and no number
        open(library(count = 15, sectionOf = "n <= 6 ? 1 : n <= 12 ? 2 : null"))
        waitFor(hasTestTag("volume-volume:2"))
        onNodeWithTag("volume-volume:1").assertIsSelected()
        waitFor(hasText("Volume 1"))
        waitFor(hasText("Volume 2"))
        waitFor(hasTestTag("volume-loose"))
        waitFor(hasText("Other chapters"))
        onNodeWithTag("volume-loose").performClick()
        waitFor(chapter(15))
        assertTrue(hasNo(chapter(1)))
    }

    @Test fun aSingleVolumeShowsNoShelfButKeepsTheDownloadHeading() = runDesktopComposeUiTest(420, 2000) {
        open(library(count = 8))
        waitFor(chapter(8))
        assertTrue(hasNo(hasTestTag("volume-block:1")))
        waitFor(hasText("Download volume"))
    }

    @Test fun theShelfEndsWithANewVolumeTile() = runDesktopComposeUiTest(420, 2000) {
        open(library())
        waitFor(hasTestTag("volume-block:3"))
        waitFor(hasTestTag("volume-new"))
    }

    @Test fun withoutAShelfNewVolumeIsInThePageMenu() = runDesktopComposeUiTest(420, 2000) {
        open(library(count = 8))
        waitFor(chapter(8))
        assertTrue(hasNo(hasTestTag("volume-new")))
        onNode(hasContentDescription("More options")).performClick()
        waitFor(hasText("New volume"))
    }

    @Test fun savingANewVolumeWithARangeSplitsTheSeriesAndChoosesIt() = runDesktopComposeUiTest(420, 2000) {
        val lib = library()
        open(lib)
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

    @Test fun theVolumeMenuOfAnOwnVolumeOffersRenameChangeCoverAndDelete() = runDesktopComposeUiTest(420, 2000) {
        val lib = library()
        runBlocking { lib.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        waitFor(hasContentDescription("Volume options"))
        onNode(hasContentDescription("Volume options")).performClick()
        waitFor(hasText("Rename"))
        waitFor(hasText("Change chapters"))
        waitFor(hasText("Change cover"))
        waitFor(hasText("Delete volume"))
        waitFor(hasText("New volume"))
    }

    @Test fun changeChaptersOpensTheSameDialogPrefilledAsEditVolume() = runDesktopComposeUiTest(420, 2000) {
        val lib = library()
        runBlocking { lib.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        waitFor(hasContentDescription("Volume options"))
        onNode(hasContentDescription("Volume options")).performClick()
        onNode(hasText("Change chapters")).performClick()
        waitFor(hasText("Edit volume"))
        waitFor(hasTestTag("volume-title") and hasText("Arc A"))
    }

    @Test fun deletingAnOwnVolumeRemovesItAtOnceAndItsChaptersFallBackToBlocks() = runDesktopComposeUiTest(420, 2000) {
        val lib = library()
        runBlocking { lib.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        waitFor(hasContentDescription("Volume options"))
        onNode(hasContentDescription("Volume options")).performClick()
        onNode(hasText("Delete volume")).performClick()
        waitFor(hasTestTag("volume-block:3"))
        assertTrue(customs(lib).isEmpty())
    }

    @Test fun restoreSourceVolumesAsksThenClearsTheOwnVolumes() = runDesktopComposeUiTest(420, 2000) {
        val lib = library()
        runBlocking { lib.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        waitFor(hasContentDescription("More options"))
        onNode(hasContentDescription("More options")).performClick()
        onNode(hasText("Restore source volumes")).performClick()
        waitFor(hasText("Restore") and hasClickAction())
        assertEquals(1, customs(lib).size, "nothing is cleared before the confirmation")
        onNode(hasText("Restore") and hasClickAction()).performClick()
        waitFor(hasTestTag("volume-block:3"))
        assertTrue(customs(lib).isEmpty())
    }

    @Test fun withoutOwnVolumesThePageMenuHasNoRestore() = runDesktopComposeUiTest(420, 2000) {
        open(library())
        waitFor(hasTestTag("volume-block:3"))
        onNode(hasContentDescription("More options")).performClick()
        waitFor(hasText("New volume"))
        assertTrue(hasNo(hasText("Restore source volumes")))
    }

    @Test fun aLongPressStartsSelectionAndTapsToggleRows() = runDesktopComposeUiTest(420, 2000) {
        open(library())
        waitFor(chapter(2))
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

    @Test fun movingSelectedChaptersToAnOwnVolumeCallsMoveAndEndsSelection() = runDesktopComposeUiTest(420, 2000) {
        val lib = library()
        val arc = runBlocking { lib.addCustomVolume(SRC, "m", "Arc A", 1.0, 3.0) }
        open(lib)
        waitFor(hasTestTag("volume-custom:" + arc.id))
        onNodeWithTag("volume-loose").performClick()
        waitFor(chapter(5))
        onNode(chapter(5)).performTouchInput { longClick() }
        waitFor(hasText("Move to volume") and hasClickAction())
        onNode(hasText("Move to volume") and hasClickAction()).performClick()
        waitFor(hasText("Arc A") and hasClickAction())
        onNode(hasText("Arc A") and hasClickAction()).performClick()
        waitUntilDoesNotExist(hasTestTag("chapter-selection"), 10_000)
        assertTrue("c5" in customs(lib).single().itemIds)
    }

    @Test fun movingFromABlockToANewVolumeCreatesAnOwnVolumeHoldingTheSelection() = runDesktopComposeUiTest(420, 2000) {
        val lib = library()
        open(lib)
        waitFor(chapter(2))
        onNode(chapter(2)).performTouchInput { longClick() }
        onNode(chapter(3)).performClick()
        waitFor(hasText("Move to volume") and hasClickAction())
        onNode(hasText("Move to volume") and hasClickAction()).performClick()
        waitFor(hasText("New volume") and hasClickAction())
        onNode(hasText("New volume") and hasClickAction()).performClick()
        saveNewVolume("Picks")
        waitUntilDoesNotExist(hasTestTag("chapter-selection"), 10_000)
        val picks = customs(lib).single()
        assertEquals("Picks", picks.title)
        assertEquals(setOf("c2", "c3"), picks.itemIds.toSet())
    }

    @Test fun downloadVolumeOnABlockQueuesExactlyThatBlocksChapters() = runDesktopComposeUiTest(420, 2000) {
        val lib = library()
        open(lib)
        waitFor(hasTestTag("volume-block:2"))
        onNodeWithTag("volume-block:2").performClick()
        waitFor(chapter(11))
        onNode(hasText("Download volume")).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { db.downloads().list().size } >= 10 }
        assertEquals((11..20).map { "c" + it }.toSet(), runBlocking { db.downloads().list() }.map { it.itemId }.toSet())
    }

    @Test fun downloadVolumeOnAnOwnVolumeQueuesItsChapters() = runDesktopComposeUiTest(420, 2000) {
        val lib = library()
        runBlocking { lib.addCustomVolume(SRC, "m", "Arc A", 1.0, 4.0) }
        open(lib)
        waitFor(chapter(4))
        onNode(hasText("Download volume")).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { db.downloads().list().size } >= 4 }
        assertEquals((1..4).map { "c" + it }.toSet(), runBlocking { db.downloads().list() }.map { it.itemId }.toSet())
    }
}
