package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SRC = "c.ext"

/** ADR 0019: a work's own "Organize" on its page: as its source groups it or by the global per-group setting, in groups of one size, or in the user's own. */
@OptIn(ExperimentalTestApi::class)
class SeriesOrganizeTest {
    private val db = testDatabase()

    // why: one section that pages its chapters 10 at a time; no artwork URLs (see ComicVolumesTest)
    private val pagedCode = """
const pad = (n) => (n < 10 ? "0" : "") + n;
const ch = (n) => ({ id: "c" + n, type: "comic", title: "Ch " + pad(n), url: "https://c.test/" + n,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "all", section: null, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sections: [ { id: "all", title: "All", entryCount: 25 } ] }; },
  async section(seriesId, sectionId, cursor) {
    const from = cursor ? Number(cursor) : 1;
    const to = Math.min(from + 9, 25);
    const items = [];
    for (let n = from; n <= to; n++) items.push(ch(n));
    return to < 25 ? { items, nextCursor: String(to + 1) } : { items };
  } };"""

    private val sectionsCode = """
const ch = (v, n) => ({ id: "c" + v + "-" + n, type: "comic", title: "Ch " + v + "-" + n, url: "https://c.test/" + v + "/" + n,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v" + v, section: v, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sections: [
    { id: "v1", title: "Volume 1", number: 1, entryCount: 2 },
    { id: "v2", title: "Volume 2", number: 2, entryCount: 3 } ] }; },
  async section(seriesId, sectionId) { return sectionId === "v1" ? { items: [ch(1, 1), ch(1, 2)] } : { items: [ch(2, 3), ch(2, 4), ch(2, 5)] }; } };"""

    // why: the first page says the volumes, but the walk that would make them known fails on the second
    private val brokenCode = pagedCode.replace("section: null", "section: n <= 5 ? 1 : 2").replace("const from =", "if (cursor) throw new Error('down');\n    const from =")

    private fun seededGraph(code: String): TestGraph {
        val lib = testGraph(db)
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test")) }
        return lib
    }

    private fun ComposeUiTest.open(lib: TestGraph) {
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute(SRC, "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "m")) }) } }
    }

    private fun chapter(n: Int) = hasContentDescription("Ch " + n.toString().padStart(2, '0'), substring = true)
    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)
    private fun ComposeUiTest.hasNo(m: SemanticsMatcher) = onAllNodes(m).fetchSemanticsNodes().isEmpty()
    private fun grouping(lib: TestGraph) = runBlocking { lib.seriesRepository.grouping(SRC, "m").first() }

    private fun ComposeUiTest.openOrganize() {
        waitFor(hasContentDescription("Volume options"))
        onNode(hasContentDescription("Volume options")).performClick()
        waitFor(hasTestTag("volume-organize"))
        onNodeWithTag("volume-organize").performClick()
        waitFor(hasText("Organize volumes"))
    }

    private fun ComposeUiTest.save() {
        onNodeWithTag("organize-save").performClick()
        waitUntilDoesNotExist(hasTestTag("organize-default"), 10_000)
    }

    @Test fun aWorksSizeReplacesTheGlobalOneAndAutomaticGivesItBack() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(pagedCode)
        open(lib)
        waitFor(hasTestTag("volume-block:3"))
        openOrganize()
        onNode(hasText("Automatic") and hasText("Default · 10 chapters each")).assertIsSelected()
        waitFor(hasText("This source does not say its volumes."))
        assertTrue(hasNo(hasTestTag("organize-size-15")), "the sizes are Same size's alone")
        onNodeWithTag("organize-same").performClick()
        onNodeWithTag("organize-size-10").assertIsSelected()
        onNodeWithTag("organize-size-15").performClick()
        save()
        waitUntilDoesNotExist(hasTestTag("volume-block:3"), 10_000)
        onNodeWithTag("volume-block:2").performClick()
        waitFor(chapter(16))
        waitFor(chapter(25))
        assertTrue(hasNo(chapter(15)))
        assertEquals(15 to false, grouping(lib)?.let { it.blockSize to it.overSource })

        openOrganize()
        onNodeWithTag("organize-same").assertIsSelected()
        onNodeWithTag("organize-size-15").assertIsSelected()
        onNodeWithTag("organize-default").performClick()
        save()
        waitFor(hasTestTag("volume-block:3"))
        assertNull(grouping(lib))
    }

    @Test fun anotherSizeIsTypedAndMustBeOneAGroupCanHave() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(pagedCode)
        open(lib)
        waitFor(hasTestTag("volume-block:3"))
        openOrganize()
        onNodeWithTag("organize-same").performClick()
        onNodeWithTag("organize-size-other").performClick()
        onNodeWithTag("organize-save").assertIsNotEnabled()
        onNodeWithTag("group-size-custom").performTextInput("7")
        save()
        waitFor(hasTestTag("volume-block:4"))
        assertEquals(7, grouping(lib)?.blockSize)
        openOrganize()
        onNodeWithTag("organize-size-other").assertIsSelected()
        waitFor(hasTestTag("group-size-custom") and hasText("7"))
    }

    @Test fun theSourcesVolumesAreTheDefaultAndOneSizeReplacesThem() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(sectionsCode)
        open(lib)
        waitFor(hasTestTag("volume-v1"))
        openOrganize()
        onNode(hasText("Volumes of the source") and hasText("Default · 2 volumes")).assertIsSelected()
        waitFor(hasText("Only for this series."))
        onNodeWithTag("organize-same").performClick()
        save()
        waitFor(hasTestTag("volume-block:1"))
        waitFor(hasText("Ch. 1–5 · 5 chapters"))
        assertEquals(10 to true, grouping(lib)?.let { it.blockSize to it.overSource })
        openOrganize()
        onNodeWithTag("organize-same").assertIsSelected()
        onNodeWithTag("organize-default").performClick()
        save()
        waitFor(hasTestTag("volume-v1"))
        assertNull(grouping(lib))
    }

    // why: a size kept from before the source had volumes shows nothing in their place
    @Test fun aSizeThatDoesNotReplaceTheSourcesVolumesIsNotTheChoice() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(sectionsCode)
        runBlocking { lib.seriesRepository.setGrouping(SRC, "m", 15, false) }
        open(lib)
        waitFor(hasTestTag("volume-v1"))
        openOrganize()
        onNodeWithTag("organize-default").assertIsSelected()
        onNodeWithTag("organize-same").performClick()
        onNodeWithTag("organize-size-15").assertIsSelected()
    }

    @Test fun savingWithoutAChangeKeepsWhatIsStored() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(pagedCode)
        runBlocking { lib.seriesRepository.setGrouping(SRC, "m", 15, true) }
        val stored = grouping(lib)
        open(lib)
        waitFor(hasTestTag("volume-block:2"))
        openOrganize()
        onNodeWithTag("organize-same").assertIsSelected()
        save()
        assertEquals(stored, grouping(lib))

        // why: the source sets no groups now, but the size was to replace them if it ever does
        openOrganize()
        onNodeWithTag("organize-size-20").performClick()
        save()
        waitFor(hasText("Ch. 1–20 · 20 chapters"))
        assertEquals(20 to true, grouping(lib)?.let { it.blockSize to it.overSource })
    }

    @Test fun savingTheSourcesVolumesWithoutAChangeKeepsTheSizeBehindThem() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(sectionsCode)
        runBlocking { lib.seriesRepository.setGrouping(SRC, "m", 15, false) }
        val stored = grouping(lib)
        open(lib)
        waitFor(hasTestTag("volume-v1"))
        openOrganize()
        save()
        assertEquals(stored, grouping(lib))
    }

    // why: with the source out of reach its volumes are not known, so a size chosen then could be one they override
    @Test fun aSourceThatFailsOffersNeitherOrganizeNorANewVolume() = runComposeUiTest(700, 2000) {
        val lib = seededGraph(brokenCode)
        runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        waitFor(hasTestTag("group-download"))
        assertTrue(hasNo(hasTestTag("group-organize")))
        assertTrue(hasNo(hasTestTag("volume-new")))
        onNode(hasContentDescription("Volume options")).performClick()
        waitFor(hasTestTag("volume-organize"))
        onNodeWithTag("volume-organize").assertIsNotEnabled()
        assertEquals(1, own(lib))
    }

    @Test fun myVolumesWithNoneYetStartsTheFirst() = runComposeUiTest(420, 2000) {
        open(seededGraph(pagedCode))
        waitFor(hasTestTag("volume-block:3"))
        openOrganize()
        assertTrue(hasNo(hasTestTag("organize-restore")))
        onNodeWithTag("organize-own").performClick()
        onNodeWithTag("organize-save").performClick()
        waitFor(hasTestTag("volume-title"))
    }

    @Test fun ownVolumesAreTheChoiceAndOfferANewOneAndRestore() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(pagedCode)
        runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        waitFor(hasTestTag("volume-loose"))
        openOrganize()
        onNodeWithTag("organize-own").assertIsSelected()
        waitFor(hasTestTag("organize-new"))
        onNodeWithTag("organize-restore").performClick()
        waitFor(hasText("Restore") and hasClickAction())
        assertEquals(1, own(lib))
    }

    @Test fun anotherChoiceAsksBeforeItDeletesTheOwnVolumes() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(pagedCode)
        runBlocking { lib.seriesRepository.addCustomVolume(SRC, "m", "Arc A", 1.0, 12.0) }
        open(lib)
        waitFor(hasTestTag("volume-loose"))
        openOrganize()
        onNodeWithTag("organize-same").performClick()
        onNodeWithTag("organize-size-20").performClick()
        onNodeWithTag("organize-save").performClick()
        waitFor(hasText("Delete your own groups?"))
        assertEquals(1, own(lib), "nothing is deleted before the confirmation")
        assertNull(grouping(lib))
        onNode(hasText("Delete") and hasClickAction()).performClick()
        waitFor(hasTestTag("volume-block:2"))
        waitUntilDoesNotExist(hasTestTag("volume-loose"), 10_000)
        assertEquals(0, own(lib))
        assertEquals(20, grouping(lib)?.blockSize)
    }

    private fun own(lib: TestGraph) = runBlocking { lib.seriesRepository.customVolumes(SRC, "m").first().size }
}
