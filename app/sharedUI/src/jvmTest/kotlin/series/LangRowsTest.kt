package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** ADR 0019: one row per chapter, every language's flag on it, and the translations listed in its menu. */
@OptIn(ExperimentalTestApi::class)
class LangRowsTest {
    // why: two sections, so the series page does not walk the pages of the first; v1's second page adds a translation to chapter 2
    private val code = """
const ch = (id, n, language, group) => ({ id, type: "comic", title: "Ch " + (n < 10 ? "0" : "") + n, url: "https://c.test/" + id, language, group,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v1", section: 1, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sectionLabel: "volume",
    sections: [ { id: "v1", title: "Volume 1", number: 1, entryCount: 2 }, { id: "v2", title: "Volume 2", number: 2, entryCount: 1 } ] }; },
  async section(seriesId, sectionId, cursor) {
    if (sectionId === "v2") return { items: [ { id: "s1", type: "comic", title: "Ch 09", url: "https://c.test/s1", language: "pt-BR",
      entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v2", section: 2, number: 9 } } ] };
    if (cursor) return { items: [ ch("c2-en", 2, "en", null) ] };
    return { items: [ ch("c1-ja", 1, "ja", null), ch("c1-en", 1, "en", "EN Scans"), ch("c1-pt", 1, "pt-BR", "Scans BR"), ch("c1-ko", 1, "ko", null), ch("c2-ja", 2, "ja", null) ], nextCursor: "2" };
  } };"""

    private fun seededGraph(): TestGraph {
        val lib = testGraph(testDatabase())
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test")) }
        runBlocking { lib.prefs.set(ReadingLanguagesPref, "pt,en,ja,ko") }
        return lib
    }

    private fun ComposeUiTest.open(lib: TestGraph, history: HistoryRepository = lib.history) {
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m"), history = history) }) } }
    }

    private fun chapter(n: Int) = hasContentDescription("Ch 0$n", substring = true)
    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)
    private fun ComposeUiTest.count(m: SemanticsMatcher) = onAllNodes(m).fetchSemanticsNodes().size
    private fun ComposeUiTest.description(m: SemanticsMatcher) = onAllNodes(m).fetchSemanticsNodes().single().config[SemanticsProperties.ContentDescription].joinToString()

    @Test fun oneRowPerChapterWithEveryFlag() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        // why: the source's first load runs on the JS runtime
        waitFor(chapter(1))
        waitForIdle()
        assertEquals(1, count(chapter(1)))
        val text = description(chapter(1))
        assertTrue("Portuguese (Brazil)" in text, text)
        // why: the list item merges its own descendants, so the flag strip's description is a node under the row's, not part of it
        assertEquals(1, count(hasContentDescription("Languages: Portuguese (Brazil), English, Japanese, Korean")))
        onNodeWithTag("entry-flags-more", useUnmergedTree = true).assertTextEquals("+1")
    }

    @Test fun aLaterPageJoinsTheRow() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        waitFor(chapter(2))
        // why: the footer pulls the second page when it comes into view, which is a JS call
        waitUntil(timeoutMillis = 10_000) { count(hasContentDescription("Languages: English, Japanese")) == 1 }
        assertEquals(1, count(chapter(2)))
    }

    @Test fun theMenuListsEveryTranslation() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        waitFor(chapter(1))
        waitForIdle()
        onAllNodes(hasContentDescription("More") and hasAnyAncestor(chapter(1))).onFirst().performClick()
        waitFor(hasText("Read in") and hasText("4 versions"))
        assertEquals(0, count(hasTestTag("entry-language-c1-en")))
        onNode(hasText("Read in")).performClick()
        for (id in listOf("c1-pt", "c1-en", "c1-ja", "c1-ko")) waitFor(hasTestTag("entry-language-$id"))
        waitFor(hasText("English") and hasText("EN Scans"))
    }

    @Test fun theMenuMarksTheChapterWhicheverReleaseWasRead() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        fun read() = runBlocking { lib.db.history().observeOfSeries("c.ext", "m").first().filter { it.finished }.map { it.itemId } }
        fun pick(action: String) {
            onAllNodes(hasContentDescription("More") and hasAnyAncestor(chapter(1))).onFirst().performClick()
            waitFor(hasText(action) and hasClickAction())
            onNode(hasText(action) and hasClickAction()).performClick()
            waitUntilDoesNotExist(hasText("Read in"), 10_000)
        }
        val cleared = mutableListOf<Set<String>>()
        val history = object : HistoryRepository by lib.history {
            override suspend fun markUnwatched(source: String, itemIds: List<String>) {
                cleared += itemIds.toSet()
                lib.history.markUnwatched(source, itemIds)
            }
        }
        // why: the row opens the Portuguese release, and two others are what was read
        val others = listOf("c1-ja", "c1-ko").map { PlayItem("c.ext", it, ContentType.COMIC, "Ch 01", "https://c.test/$it", entry = EntryRef("m", "Manga", "v1", 1, 1.0)) }
        runBlocking { lib.history.markWatched(others) }
        open(lib, history)
        waitFor(chapter(1) and hasContentDescription("Watched", substring = true))
        pick("Mark as unread")
        waitUntil(timeoutMillis = 10_000) { read().isEmpty() }
        assertEquals(listOf(setOf("c1-ja", "c1-ko")), cleared.toList(), "one change, not one per release")
        waitUntil(timeoutMillis = 10_000) { count(chapter(1) and hasContentDescription("Watched", substring = true)) == 0 }
        pick("Mark as read")
        waitUntil(timeoutMillis = 10_000) { read() == listOf("c1-pt") }
    }

    @Test fun aSingleTranslationLooksAsBefore() = runComposeUiTest(420, 2000) {
        open(seededGraph())
        waitFor(hasTestTag("volume-v2"))
        onNodeWithTag("volume-v2").performClick()
        waitFor(chapter(9))
        waitForIdle()
        assertEquals(0, count(hasTestTag("entry-flags")))
        onAllNodes(hasContentDescription("More") and hasAnyAncestor(chapter(9))).onFirst().performClick()
        waitForIdle()
        assertEquals(0, onAllNodesWithTag("entry-language-s1").fetchSemanticsNodes().size)
        assertEquals(0, count(hasText("Read in")))
    }

    @Test fun selectingARowSelectsEveryTranslation() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        open(lib)
        waitFor(chapter(1))
        waitForIdle()
        onNode(chapter(1)).performTouchInput { longClick() }
        waitFor(hasText("1 selected"))
        waitFor(hasContentDescription("Move to volume") and hasClickAction())
        onNode(hasContentDescription("Move to volume") and hasClickAction()).performClick()
        waitFor(hasText("New volume") and hasClickAction())
        onNode(hasText("New volume") and hasClickAction()).performClick()
        waitFor(hasTestTag("volume-title"))
        onNodeWithTag("volume-title").performTextInput("Picks")
        onNode(hasText("Save") and hasClickAction()).performClick()
        waitUntilDoesNotExist(hasTestTag("chapter-selection"), 10_000)
        val ids = runBlocking { lib.seriesRepository.customVolumes("c.ext", "m").first() }.single().itemIds
        assertTrue(ids.containsAll(listOf("c1-ja", "c1-en", "c1-pt", "c1-ko")), ids.toString())
    }
}
