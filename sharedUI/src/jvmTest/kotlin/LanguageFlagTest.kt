package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.installUnsigned
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class LanguageFlagTest {
    @Test fun aTagMapsToTheCountryOfItsFlag() {
        val cases = mapOf(
            "en" to "US", "pt" to "BR", "pt-PT" to "PT", "pt-br" to "BR", "es-419" to "MX", "es-LA" to "MX",
            "zh-Hant" to "TW", "zh-HK" to "HK", "zh" to "CN", "ja" to "JP", "en-GB" to "US",
        )
        for ((tag, country) in cases) assertEquals(country, flagCountry(tag), tag)
        assertNull(flagCountry("xx"))
    }

    @Test fun everyBundledFlagDraws() = runDesktopComposeUiTest(400, 800) {
        val tags = mapOf("US" to "en", "BR" to "pt", "PT" to "pt-PT", "ES" to "es", "MX" to "es-419", "CN" to "zh", "HK" to "zh-HK", "TW" to "zh-Hant", "JP" to "ja", "KR" to "ko", "FR" to "fr", "DE" to "de", "IT" to "it", "RU" to "ru", "SA" to "ar", "IN" to "hi", "ID" to "id", "NL" to "nl", "PL" to "pl", "SE" to "sv", "TH" to "th", "TR" to "tr", "UA" to "uk", "VN" to "vi")
        setContent { Column { tags.values.forEach { LanguageFlag(it) } } }
        for (c in tags.keys) onNodeWithTag("language-flag-$c").assertExists()
    }

    @Test fun anUnknownTagShowsTheGenericIcon() = runDesktopComposeUiTest {
        setContent { LanguageFlag("xx") }
        onNodeWithTag("language-flag-none").assertExists()
    }

    @Test fun aChapterRowShowsItsFlagAndGroup() = runDesktopComposeUiTest(420, 900) {
        val db = testDatabase()
        val lib = testLibrary(db)
        val code = """
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sectionLabel: "volume", sections: [ { id: "v1", title: "Volume 1", number: 1, entryCount: 1 } ] }; },
  async section(seriesId, sectionId) { return { items: [ { id: "c1-1", type: "comic", title: "Ch 1-1", url: "https://c.test/1/1", language: "pt-BR", group: "Scans BR",
    entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v1", section: 1, number: 1 } } ] }; } };"""
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"1.28.0","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking { lib.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test")) }
        runBlocking { lib.set(ReadingLanguagesPref, "pt") }
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(lib, SeriesRoute("c.ext", "m"), onBack = {}) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("language-flag-BR"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        waitUntilAtLeastOneExists(hasContentDescription("Scans BR", substring = true), 5_000)
    }
}
