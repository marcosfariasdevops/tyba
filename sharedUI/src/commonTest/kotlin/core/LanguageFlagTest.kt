package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.series.testSeriesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// why: MangaDex's API docs name only ISO 639-1 plus -region and a few exceptions, so this is their union with the tags of issue #390 and MangaDex's language filter
private const val MANGADEX_TAGS = "ar az be bg bn ca cs cv da de el en eo es es-la et eu fa fi fr ga he hi hr hu hy id it ja ja-ro jv ka kk ko ko-ro la lt lv mn ms my ne nl no pl pt pt-br ro ru sk sl sq sr sv ta te th ti tl tr uk ur uz vi zh zh-hk zh-ro"

@OptIn(ExperimentalTestApi::class)
class LanguageFlagTest : UiTest() {
    @Test fun aTagMapsToTheCountryOfItsFlag() {
        val cases = mapOf(
            "en" to "US", "pt" to "BR", "pt-PT" to "PT", "pt-br" to "BR", "es-419" to "MX", "es-LA" to "MX",
            "zh-Hant" to "TW", "zh-HK" to "HK", "zh" to "CN", "ja" to "JP", "en-GB" to "GB", "ja-ro" to "JP",
        )
        for ((tag, country) in cases) assertEquals(country, flagCountry(tag), tag)
        assertNull(flagCountry("xx"))
    }

    @Test fun everyMangaDexLanguageHasAFlagOrABadge() {
        for (tag in MANGADEX_TAGS.split(' ')) {
            when (val mark = flagMark(tag)) {
                is FlagMark.Country -> assertTrue(mark.code in bundledFlagCodes, tag)
                is FlagMark.Letters -> assertTrue(mark.text.length in 1..3, tag)
            }
        }
    }

    @Test fun romanizedTagsKeepTheBaseFlagAndAreMarked() {
        assertEquals(FlagMark.Country("JP", true), flagMark("ja-ro"))
        assertEquals(FlagMark.Country("KR", true), flagMark("ko-ro"))
        assertEquals(FlagMark.Country("CN", true), flagMark("zh-ro"))
        assertEquals(FlagMark.Country("RO", false), flagMark("ro"))
    }

    @Test fun languagesWithoutACountryGetLetters() {
        assertEquals(FlagMark.Letters("LA"), flagMark("la"))
        assertEquals(FlagMark.Letters("EO"), flagMark("eo"))
        assertEquals(FlagMark.Letters("CA"), flagMark("ca"))
    }

    @Test fun anUnknownTagShowsLetters() = runComposeUiTest {
        setContent { LanguageFlag("xx") }
        onNodeWithTag("language-flag-letters-XX").assertExists()
    }

    @Test fun aBlankTagShowsTheGenericIcon() = runComposeUiTest {
        setContent { LanguageFlag(null) }
        onNodeWithTag("language-flag-none").assertExists()
    }

    @Test fun aRomanizedFlagCarriesItsBadgeAndALettersBadgeDraws() = runComposeUiTest {
        setContent {
            Column {
                LanguageFlag("ja-ro")
                LanguageFlag("la")
            }
        }
        onNodeWithTag("language-flag-JP").assertExists()
        onNodeWithTag("language-flag-romanized", useUnmergedTree = true).assertExists()
        onNodeWithTag("language-flag-letters-LA").assertExists()
    }

    @Test fun everyBundledFlagDraws() = runComposeUiTest(400, 800) {
        val chunks = bundledFlagCodes.sorted().chunked(40)
        var shown by mutableIntStateOf(0)
        setContent { Column { chunks[shown].forEach { CountryFlag(it, height = 4.dp) } } }
        chunks.forEachIndexed { index, chunk ->
            shown = index
            waitForIdle()
            for (c in chunk) onNodeWithTag("language-flag-$c").assertExists()
        }
    }

    @Test fun aChapterRowShowsItsFlagAndGroup() = runComposeUiTest(420, 2000) {
        val db = testDatabase()
        val lib = testGraph(db)
        val code = """
globalThis.extension = {
  async series(id) { return { id, title: "Manga", url: "https://c.test/m", type: "comic", sectionLabel: "volume", sections: [ { id: "v1", title: "Volume 1", number: 1, entryCount: 1 } ] }; },
  async section(seriesId, sectionId) { return { items: [ { id: "c1-1", type: "comic", title: "Ch 1-1", url: "https://c.test/1/1", language: "pt-BR", group: "Scans BR",
    entry: { seriesId: "m", seriesTitle: "Manga", sectionId: "v1", section: 1, number: 1 } } ] }; } };"""
        val mb = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test")) }
        runBlocking { lib.prefs.set(ReadingLanguagesPref, "pt") }
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("c.ext", "m")) }) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("language-flag-BR"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        waitUntilAtLeastOneExists(hasContentDescription("Scans BR", substring = true), 5_000)
    }
}
