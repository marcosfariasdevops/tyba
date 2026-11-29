package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.extensionapi.SectionTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.entryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.resolvedReadingMode
import io.gitlab.marcosfariasdev.tyba.extensionapi.sectionTerm
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV26Test {
    @Test fun minApi() {
        requireLoadable(manifest(minApi = "1.26.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.34.0")) }
    }

    private suspend fun rt(c: String) = ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.26.0"), c), { error("no http") }, MemoryStore())

    @Test fun aBundleWithPagesDecodesImagesAndHeaders() = runTest {
        val code = """globalThis.extension = { pages: (id) => ({
          images: [{ url: "https://example.org/" + id + "/1.png", width: 1000, height: 1500 }, { url: "https://example.org/" + id + "/2.png" }],
          headers: { Referer: "https://example.org/" } }) };"""
        rt(code).use { r ->
            assertTrue(r.hasPages())
            assertEquals(
                Pages(listOf(PageImage("https://example.org/c1/1.png", 1000, 1500), PageImage("https://example.org/c1/2.png")), mapOf("Referer" to "https://example.org/")),
                r.pages("c1"),
            )
        }
    }

    @Test fun headersDefaultToEmpty() = runTest {
        rt("""globalThis.extension = { pages: () => ({ images: [] }) };""").use { assertEquals(Pages(emptyList()), it.pages("c")) }
    }

    @Test fun aBundleWithoutPagesHasNone() = runTest {
        rt("""globalThis.extension = { search: () => ({ items: [] }) };""").use { assertFalse(it.hasPages()) }
    }

    @Test fun comicSerializesAsComic() {
        assertEquals("\"comic\"", lenientJson.encodeToString(ContentType.serializer(), ContentType.COMIC))
        val item = lenientJson.decodeFromString(Item.serializer(), """{"id":"i","type":"comic","title":"t","url":"u"}""")
        assertEquals(ContentType.COMIC, item.type)
    }

    @Test fun readingModeResolvesAndUnknownIsNull() {
        fun s(mode: String?) = Series("i", "t", "u", type = ContentType.COMIC, readingMode = mode)
        assertEquals(ReadingMode.VERTICAL, s("vertical").resolvedReadingMode())
        assertEquals(ReadingMode.PAGED_LTR, s("paged-ltr").resolvedReadingMode())
        assertEquals(ReadingMode.PAGED_RTL, s("paged-rtl").resolvedReadingMode())
        assertNull(s("diagonal").resolvedReadingMode())
        assertNull(s(null).resolvedReadingMode())
        val decoded = lenientJson.decodeFromString(Series.serializer(), """{"id":"i","title":"t","url":"u","type":"comic","readingMode":"paged-rtl"}""")
        assertEquals(ReadingMode.PAGED_RTL, decoded.resolvedReadingMode())
    }

    @Test fun comicTermsDefaultToVolumeAndChapter() {
        val s = Series("i", "t", "u", type = ContentType.COMIC)
        assertEquals(SectionTerm.VOLUME to EntryTerm.CHAPTER, s.sectionTerm() to s.entryTerm())
        val arcs = s.copy(sectionLabel = "arc")
        assertEquals(SectionTerm.ARC, arcs.sectionTerm())
    }
}
