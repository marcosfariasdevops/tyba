package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContentLanguageTest {
    private val bundle = """globalThis.extension = { async search(q) { return { items: [{ id: contentLanguage, type: "video", title: "t", url: "https://example.org/" }] }; } };"""
    private val none = HttpFetcher { error("no network") }

    private fun item(
        title: String = "Translated",
        originalTitle: String? = "Original",
        originalLanguage: String? = "pt-BR",
        textLanguage: String? = "en",
    ) = Item("v", ContentType.VIDEO, title, "https://example.org/v", originalTitle = originalTitle, originalLanguage = originalLanguage, textLanguage = textLanguage)

    @Test fun extensionsReadTheContentLanguage() = runTest {
        val seen = ExtensionRuntime.load(VerifiedExtension(manifest(), bundle), none, MemoryStore(), contentLanguage = "pt-BR").use { it.search("q").items.single().id }
        assertEquals("pt-BR", seen)
    }

    @Test fun theAppLanguageIsTheDefault() {
        assertEquals("pt-BR", contentLanguageFor("", "pt-BR"))
        assertEquals("pt-BR", contentLanguageFor(APP_LANGUAGE, "pt-BR"))
        assertEquals(ORIGINAL_TEXT, contentLanguageFor(ORIGINAL_TEXT, "pt-BR"))
        assertEquals("ja", contentLanguageFor("ja", "pt-BR"))
    }

    @Test fun aSourcePickBeatsTheGlobalOne() {
        assertEquals("original", titlesLanguagePick("", "original"))
        assertEquals("ja-ro", titlesLanguagePick("ja-ro", "original"))
    }

    @Test fun keptLanguagesKeepTheirOrderAndDefaultToTheAppLanguage() {
        assertEquals(listOf("pt"), keptLanguagesFor("", "pt-BR"))
        assertEquals(listOf("zh"), keptLanguagesFor("", "zh-Hans"))
        assertEquals(listOf("en", "ja", "pt-BR"), keptLanguagesFor(" en , , ja , pt-BR ", "pt-BR"))
        assertEquals(listOf("pt-BR", "ja"), keptLanguagesFor("pt-BR,ja", "en-US"))
    }

    @Test fun otherLanguagesFallBackToTheLegacyRuleUntilChosen() {
        assertEquals(APP_LANGUAGE, otherLanguagesRule("", ""))
        assertEquals(APP_LANGUAGE, otherLanguagesRule("", APP_LANGUAGE))
        assertEquals(ORIGINAL_TEXT, otherLanguagesRule("", ORIGINAL_TEXT))
        assertEquals("ja", otherLanguagesRule("", "ja"))
        assertEquals(ORIGINAL_TEXT, otherLanguagesRule(ORIGINAL_TEXT, "ja"))
        assertEquals("en", otherLanguagesRule("en", "original"))
    }

    @Test fun readIsComparedByPrimarySubtagAndCase() {
        assertTrue(isRead("pt", listOf("pt-BR")))
        assertTrue(isRead("pt-BR", listOf("pt")))
        assertTrue(isRead("pt-PT", listOf("pt-BR")))
        assertTrue(isRead("zh-Hans", listOf("zh")))
        assertTrue(isRead("PT-br", listOf("pt")))
        assertTrue(isRead("ja", listOf("PT", "JA")))
        assertFalse(isRead(null, listOf("pt")))
        assertFalse(isRead("", listOf("pt")))
        assertFalse(isRead("ja", listOf("pt", "en")))
    }

    @Test fun chooseTextOnAnItemShowsTheOriginalOnlyWhenItsLanguageIsReadAndTheTitleExists() {
        val raw = item()
        assertEquals("Original", chooseText(raw, listOf("pt")).title)
        assertEquals("Translated", chooseText(raw, listOf("ja")).title)
        assertEquals("Translated", chooseText(raw.copy(originalTitle = null), listOf("pt")).title)
        assertEquals("Translated", chooseText(raw.copy(originalLanguage = null), listOf("pt")).title)
    }

    @Test fun chooseTextOnADetailPicksTitleAndDescriptionIndependently() {
        val raw = Detail(item(), description = "Translated description", originalDescription = "Original description")
        val read = chooseText(raw, listOf("pt-BR"))
        assertEquals("Original", read.item.title)
        assertEquals("Original description", read.description)
        val noTitle = chooseText(raw.copy(item = raw.item.copy(originalTitle = null)), listOf("pt"))
        assertEquals("Translated", noTitle.item.title)
        assertEquals("Original description", noTitle.description)
        val noDescription = chooseText(raw.copy(originalDescription = null), listOf("pt"))
        assertEquals("Original", noDescription.item.title)
        assertEquals("Translated description", noDescription.description)
        assertEquals(raw, chooseText(raw, listOf("ja")))
    }

    @Test fun chooseTextOnASeriesShowsTheOriginalOnlyWhenItsLanguageIsReadAndTheTextExists() {
        val raw = Series(
            "s",
            "Translated",
            "https://example.org/s",
            description = "Translated description",
            originalTitle = "Original",
            originalLanguage = "pt-BR",
            textLanguage = "en",
            originalDescription = "Original description",
        )
        val read = chooseText(raw, listOf("pt"))
        assertEquals("Original", read.title)
        assertEquals("Original description", read.description)
        assertEquals("pt-BR", read.textLanguage)
        assertEquals(raw, chooseText(raw, listOf("ja")))
        val noLanguage = raw.copy(originalLanguage = null)
        assertEquals(noLanguage, chooseText(noLanguage, listOf("pt")))
        val missingOriginal = chooseText(raw.copy(originalTitle = null, originalDescription = null), listOf("pt"))
        assertEquals("Translated", missingOriginal.title)
        assertEquals("Translated description", missingOriginal.description)
        assertEquals("en", missingOriginal.textLanguage)
    }
}
