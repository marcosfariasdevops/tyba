package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** docs/library.md: the series page's language button picks the languages of one work and reloads its chapters. */
@OptIn(ExperimentalTestApi::class)
class SeriesLanguagesTest : UiTest() {
    private fun code(languages: String) = """
const ch = (lang) => ({ id: "c-" + lang, type: "comic", title: "Chapter " + lang, url: "https://c.test/" + lang, language: lang,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v1", section: 1, number: 1 } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sectionLabel: "volume", languages: $languages, sections: [
    { id: "v1", title: "Volume 1", number: 1, entryCount: 1 } ] }; },
  async section() { return { items: ["ja", "en", "pt-br"].map(ch) }; } };"""

    private val db = testDatabase()

    private fun seededGraph(languages: String): TestGraph {
        val lib = testGraph(db)
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking {
            lib.prefs.set(ReadingLanguagesPref, "en")
            lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code(languages).encodeToByteArray()), approved = setOf("c.test"))
        }
        return lib
    }

    private fun textCode(offered: String) = """
const ch = (lang) => ({ id: "c-" + lang, type: "comic", title: "Chapter " + lang, url: "https://c.test/" + lang, language: lang,
  entry: { seriesId: "m", seriesTitle: "Translated series", sectionId: "v1", section: 1, number: 1 } });
globalThis.extension = {
  async series(id) { return { id, title: "Translated series", url: "https://c.test/m", type: "comic", sectionLabel: "volume",
    description: "Translated description", originalTitle: "Original series", originalLanguage: "ja", textLanguage: "en",
    originalDescription: "Original description", textLanguages: $offered,
    sections: [ { id: "v1", title: "Volume 1", number: 1, entryCount: 1 } ] }; },
  async section() { return { items: [ch("en")] }; },
  async localizedSeriesText(seriesId, language) { return { title: "French series", description: "French description" }; } };"""

    private fun seededTextGraph(offered: String = """["fr"]"""): TestGraph {
        val lib = testGraph(db)
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.2.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking {
            lib.prefs.set(KeptLanguagesPref, "en")
            lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), textCode(offered).encodeToByteArray()), approved = setOf("c.test"))
        }
        return lib
    }

    @Test fun pickingALanguageSavesItForTheWorkAndReloadsTheChapters() = runComposeUiTest(420, 2000) {
        val lib = seededGraph("""["ja","en","pt-br"]""")
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Chapter en", substring = true), 5_000)
        onNodeWithContentDescription("Languages").performClick()
        onNodeWithTag("work-language-en").assertIsOn()
        onNodeWithTag("work-language-pt-br").performClick()
        // why: the two languages are one row now, shown in the first language's title, with a flag strip once both are there
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("entry-flags"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("en,pt-br", runBlocking { lib.prefs.prefValue(workLanguagesPref("c.ext", "m")) })
        onNodeWithTag("work-language-default").performClick()
    }

    @Test fun aWorkWithOneLanguageHasNoButton() = runComposeUiTest(420, 2000) {
        val lib = seededGraph("""["ja"]""")
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Chapter", substring = true), 5_000)
        onAllNodesWithContentDescription("Languages").assertCountEquals(0)
    }

    @Test fun movingALanguageUpReordersThePick() = runComposeUiTest(420, 2000) {
        val lib = seededGraph("""["ja","en","pt-br"]""")
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Chapter en", substring = true), 5_000)
        onNodeWithContentDescription("Languages").performClick()
        onNodeWithTag("work-language-pt-br").performClick()
        // why: the two languages are one row now, shown in the first language's title, with a flag strip once both are there
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("entry-flags"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        val actions = onNodeWithTag("work-language-pt-br").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnUiThread { actions.first { it.label.startsWith("Move") && it.label.endsWith("up") }.action() }
        waitForIdle()
        assertEquals("pt-br,en", runBlocking { lib.prefs.prefValue(workLanguagesPref("c.ext", "m")) })
    }

    @Test fun aLongListIsBoundedAndScrolls() = runComposeUiTest(420, 900) {
        val tags = listOf(
            "en", "ja", "pt-br", "de", "fr", "es", "it", "ru", "ko", "zh", "ar", "hi", "nl", "pl", "tr", "sv", "da", "fi", "no", "cs",
            "el", "he", "hu", "id", "ro", "th", "uk", "vi", "bg", "hr", "sk", "sl", "sr", "lt", "lv", "et", "ms", "fa", "bn", "ta", "te", "ur", "ca", "eu", "gl",
        )
        assertEquals(45, tags.size)
        val lib = seededGraph(tags.joinToString(",", "[", "]") { "\"$it\"" })
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Languages"), 5_000)
        onNodeWithContentDescription("Languages").performClick()
        val bounds = onNodeWithTag("language-picker").getBoundsInRoot()
        assertTrue((bounds.bottom - bounds.top) <= 900.dp, "picker is ${(bounds.bottom - bounds.top)} tall")
        onNodeWithTag("language-list").performScrollToNode(hasTestTag("work-language-gl"))
        onNodeWithTag("work-language-gl").assertExists()
    }

    private fun ComposeUiTest.pick(line: String) {
        onNodeWithTag("translate-action").performClick()
        onNode(hasText(line) and hasAnyAncestor(hasTestTag("translate-menu"))).performClick()
    }

    @Test fun theIconBesideTheNameChangesTheTitleAndTheDescription() = runComposeUiTest(420, 2000) {
        val lib = seededTextGraph()
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasTestTag("translate-action"), 5_000)
        val title = onNodeWithTag("detail-title").getBoundsInRoot()
        val icon = onNodeWithTag("translate-action").getBoundsInRoot()
        assertTrue(icon.left >= title.right && icon.top < title.bottom && icon.bottom > title.top, "$icon is not beside $title")
        pick("Japanese")
        waitUntilAtLeastOneExists(hasText("Original series"), 5_000)
        onNodeWithTag("detail-tab-about").performClick()
        waitUntilAtLeastOneExists(hasText("Original description"), 5_000)
        pick("French")
        waitUntilAtLeastOneExists(hasText("French series"), 5_000)
        waitUntilAtLeastOneExists(hasText("French description"), 5_000)
    }

    @Test fun aLongListOfLanguagesOpensFromTheMenu() = runComposeUiTest(420, 2000) {
        val lib = seededTextGraph("""["fr","de","es","it","ko"]""")
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntilAtLeastOneExists(hasTestTag("translate-action"), 5_000)
        pick("More languages")
        waitUntilAtLeastOneExists(hasTestTag("language-fr"), 5_000)
        onNodeWithTag("language-fr").performClick()
        waitUntilAtLeastOneExists(hasText("French series"), 5_000)
    }

    @Test fun aPageHasOneControlForItsLanguage() = listOf(420, 700, 1300).forEach { width ->
        runComposeUiTest(width, 1200) {
            val lib = seededTextGraph()
            setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
            waitUntilAtLeastOneExists(hasTestTag("translate-action"), 5_000)
            onAllNodes(hasContentDescription("Title language", substring = true)).assertCountEquals(1)
            onNodeWithContentDescription("More options").performClick()
            waitForIdle()
            onNodeWithText("More languages").assertDoesNotExist()
        }
    }
}
