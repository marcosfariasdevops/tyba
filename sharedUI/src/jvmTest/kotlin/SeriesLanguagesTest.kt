package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.installUnsigned
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** ADR 0089: the series page's language button picks the languages of one work and reloads its chapters. */
@OptIn(ExperimentalTestApi::class)
class SeriesLanguagesTest {
    private fun code(languages: String) = """
const ch = (lang) => ({ id: "c-" + lang, type: "comic", title: "Chapter " + lang, url: "https://c.test/" + lang, language: lang,
  entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v1", section: 1, number: 1 } });
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sectionLabel: "volume", languages: $languages, sections: [
    { id: "v1", title: "Volume 1", number: 1, entryCount: 1 } ] }; },
  async section() { return { items: ["ja", "en", "pt-br"].map(ch) }; } };"""

    private val db = testDatabase()

    private fun library(languages: String): Library {
        val lib = testLibrary(db)
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"1.26.0","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking {
            lib.set(ReadingLanguagesPref, "en")
            lib.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code(languages).encodeToByteArray()), approved = setOf("c.test"))
        }
        return lib
    }

    @Test fun pickingALanguageSavesItForTheWorkAndReloadsTheChapters() = runDesktopComposeUiTest(420, 900) {
        val lib = library("""["ja","en","pt-br"]""")
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(lib, SeriesRoute("c.ext", "m"), onBack = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Chapter en", substring = true), 5_000)
        onNodeWithContentDescription("Languages").performClick()
        onNodeWithTag("work-language-en").assertIsOn()
        onNodeWithTag("work-language-pt-br").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Chapter pt-br", substring = true), 5_000)
        assertEquals("en,pt-br", runBlocking { lib.prefValue(workLanguagesPref("c.ext", "m")) })
        onNodeWithTag("work-language-default").performClick()
        waitUntil(timeoutMillis = 15_000) { runBlocking { lib.prefValue(workLanguagesPref("c.ext", "m")) } == "" }
    }

    @Test fun aWorkWithOneLanguageHasNoButton() = runDesktopComposeUiTest(420, 900) {
        val lib = library("""["ja"]""")
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(lib, SeriesRoute("c.ext", "m"), onBack = {}) } }
        waitUntilAtLeastOneExists(hasContentDescription("Chapter", substring = true), 5_000)
        onAllNodesWithContentDescription("Languages").assertCountEquals(0)
    }
}
