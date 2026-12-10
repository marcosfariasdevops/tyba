package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.BookContent
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.SectionTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import io.gitlab.marcosfariasdev.tyba.extensionapi.entryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.sectionTerm
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ApiV34Test {
    @Test fun minApi() {
        assertEquals("1.38.0", API_VERSION)
        requireLoadable(manifest(minApi = "1.34.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.39.0")) }
    }

    private suspend fun rt(code: String, minApi: String = "1.34.0") = ExtensionRuntime.load(VerifiedExtension(manifest(minApi = minApi), code), { error("no http") }, MemoryStore())

    @Test fun bookSerializesAsBook() {
        assertEquals("\"book\"", lenientJson.encodeToString(ContentType.serializer(), ContentType.BOOK))
        assertEquals(ContentType.BOOK, lenientJson.decodeFromString(ContentType.serializer(), "\"book\""))
    }

    @Test fun theBookTypeNeedsApi134() {
        val withType = manifest(minApi = "1.34.0").copy(types = listOf(ContentType.BOOK))
        requireLoadable(withType)
        assertFailsWith<ExtensionRejected> { requireLoadable(withType.copy(minApi = "1.33.0")) }
    }

    @Test fun aSourceTypeBookNeedsApi134() {
        val src = SourceSpec("a", "A", types = listOf(ContentType.BOOK))
        requireLoadable(manifest(minApi = "1.34.0").copy(sources = listOf(src)))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.33.0").copy(sources = listOf(src))) }
    }

    @Test fun anEpubUrlDecodes() = runTest {
        rt("""globalThis.extension = { book: (id) => ({ epub: "https://example.org/" + id + ".epub" }) };""").use {
            assertTrue(it.hasBook())
            assertEquals(BookContent(epub = "https://example.org/b1.epub"), it.book("b1"))
        }
    }

    @Test fun anHtmlChapterDecodesWithBaseUrlAndHeaders() = runTest {
        val code = """globalThis.extension = { book: () => ({ html: "<p>Hi</p>", baseUrl: "https://example.org/c/", headers: { Referer: "https://example.org/" } }) };"""
        rt(code).use { assertEquals(BookContent(html = "<p>Hi</p>", baseUrl = "https://example.org/c/", headers = mapOf("Referer" to "https://example.org/")), it.book("c")) }
    }

    @Test fun bothShapesOrNeitherIsRefused() = runTest {
        rt("""globalThis.extension = { book: () => ({ epub: "https://example.org/a.epub", html: "<p/>" }) };""").use { assertFailsWith<ExtensionRejected> { it.book("x") } }
        rt("""globalThis.extension = { book: () => ({}) };""").use { assertFailsWith<ExtensionRejected> { it.book("x") } }
    }

    @Test fun aNonHttpEpubIsRefused() = runTest {
        rt("""globalThis.extension = { book: () => ({ epub: "file:///etc/passwd" }) };""").use { assertFailsWith<ExtensionRejected> { it.book("x") } }
    }

    @Test fun hasBookIsFalseWithoutTheFunction() = runTest {
        rt("""globalThis.extension = { search: () => ({ items: [] }) };""").use { assertFalse(it.hasBook()) }
    }

    @Test fun hasBookIsFalseUnderAnOlderManifest() = runTest {
        rt("""globalThis.extension = { book: () => ({ html: "<p/>" }) };""", minApi = "1.33.0").use { assertFalse(it.hasBook()) }
    }

    @Test fun bookTermsDefaultToVolumeAndChapter() {
        val s = Series("i", "t", "u", type = ContentType.BOOK)
        assertEquals(SectionTerm.VOLUME to EntryTerm.CHAPTER, s.sectionTerm() to s.entryTerm())
    }
}
