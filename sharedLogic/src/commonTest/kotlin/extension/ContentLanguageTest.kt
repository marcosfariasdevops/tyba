package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ContentLanguageTest {
    private val bundle = """globalThis.extension = { async search(q) { return { items: [{ id: contentLanguage, type: "video", title: "t", url: "https://example.org/" }] }; } };"""
    private val none = HttpFetcher { error("no network") }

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
}
