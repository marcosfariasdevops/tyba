package io.gitlab.marcosfariasdev.tyba.sharedlogic.series

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRuntime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MemoryStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.VerifiedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.effectiveWorkLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val SOURCE = "test.ext"

private const val BUNDLE = """
const ch = (id, language) => ({ id, type: "comic", title: id, url: "https://example.org/" + id, language,
  entry: { seriesId: "cm", seriesTitle: "Comic", sectionId: "v1", section: 1, number: 1 } });
globalThis.extension = {
  async series(id) { return { id, title: "Comic", url: "u", type: "comic", sections: [ { id: "v1", title: "Volume 1", number: 1 } ] }; },
  async search() { return { items: [ch(readingLanguages.join(","), "en")] }; },
  async section() { return { items: [ch("a", "ja"), ch("b", "en"), ch("c", "pt-br"), ch(readingLanguages.join(","), "pt-br")] }; } };"""

class WorkLanguagesTest {
    private val global = listOf("pt", "en")

    @Test fun anEmptyPickKeepsTheTagsTheGlobalListCoversInItsOrder() {
        assertEquals(listOf("pt-br", "en"), effectiveWorkLanguages("", global, listOf("ja", "en", "pt-br")))
    }

    @Test fun aWorkWithNoOverlapGetsItsFirstLanguage() {
        assertEquals(listOf("ja"), effectiveWorkLanguages("", global, listOf("ja", "ko")))
    }

    @Test fun aWorkListingNoLanguagesGetsTheGlobalList() {
        assertEquals(global, effectiveWorkLanguages("", global, emptyList()))
    }

    @Test fun aPickWins() {
        assertEquals(listOf("ja"), effectiveWorkLanguages("ja", global, listOf("ja", "en")))
        assertEquals(listOf("pt-br"), effectiveWorkLanguages("PT-BR", global, listOf("ja", "pt-br")))
    }

    @Test fun aPickKeepsItsOwnOrder() {
        assertEquals(listOf("en", "ja"), effectiveWorkLanguages("en,ja", global, listOf("ja", "en")))
    }

    @Test fun aPickTheWorkNoLongerListsFallsBackToTheDefault() {
        assertEquals(listOf("en"), effectiveWorkLanguages("ko", global, listOf("ja", "en")))
    }

    @Test fun theOverrideAppliesToOneCallOnly() = runBlocking<Unit> {
        val m = manifest()
        ExtensionRuntime.load(VerifiedExtension(m, BUNDLE), { error("no http") }, MemoryStore(), filter = ContentFilter(readingLanguages = listOf("en"))).use { r ->
            val ids = r.section("w", "s", languages = listOf("pt-br")).items.map { it.id }
            assertEquals(listOf("c", "pt-br"), ids)
            assertEquals("en", r.search("q").items.single().id)
        }
    }

    private val keys = Keys()

    private fun graph(): TestGraph {
        val l = TestGraph(
            testDatabase(),
            extensionHttp = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "{}") },
            scope = CoroutineScope(UnconfinedTestDispatcher()),
        )
        val mb = lenientJson.encodeToString(manifest())
        runBlocking {
            l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
            l.db.extensions().upsertInstalled(
                InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
            )
        }
        return l
    }

    @Test fun aPickFiltersTheSectionAndDropsItsCachedPage() = runBlocking<Unit> {
        val l = graph()
        l.seriesRepository.sectionEntries(SOURCE, "cm", "v1")
        assertNotNull(l.seriesRepository.cachedSectionEntries(SOURCE, "cm", "v1"))
        l.seriesRepository.pickWorkLanguages(SOURCE, "cm", listOf("ja"))
        assertEquals("ja", l.prefs.prefValue(workLanguagesPref(SOURCE, "cm")))
        assertNull(l.seriesRepository.cachedSectionEntries(SOURCE, "cm", "v1"))
        assertEquals(listOf("a"), l.seriesRepository.sectionEntries(SOURCE, "cm", "v1").items.map { it.id })
        l.seriesRepository.pickWorkLanguages(SOURCE, "cm", emptyList())
        assertEquals("", l.prefs.prefValue(workLanguagesPref(SOURCE, "cm")))
        l.scope.cancel()
    }
}
