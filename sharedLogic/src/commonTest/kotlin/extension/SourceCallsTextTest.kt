package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** ADR 0025: the host seeds and caches the source's text variants, chooses what the user reads and caches localizedText. */
class SourceCallsTextTest {
    private val code = """
        globalThis.extension = {
          async search(q) {
            return { items: [
              { id: "v", type: "video", title: "Translated", url: "https://example.org/v", originalTitle: "Original", originalLanguage: "pt-BR", textLanguage: "en" },
              { id: "w", type: "video", title: "Other translated", url: "https://example.org/w", originalTitle: "Other original", originalLanguage: "ja", textLanguage: "en" }
            ] };
          },
          async detail(id) {
            return {
              item: { id, type: "video", title: "Translated", url: "https://example.org/v", originalTitle: "Original", originalLanguage: "pt-BR", textLanguage: "en" },
              description: "Translated description", originalDescription: "Original description"
            };
          },
          async localizedText(itemId, language) {
            if (language === "fr") return null;
            const n = Number(store.get("n") ?? 0) + 1;
            store.set("n", String(n));
            return { title: itemId + "|" + language + "|" + n, description: "D" + n };
          }
        };
    """
    private val manifest = """{"id":"a.ext","name":"a.ext","version":"1.0.0","minApi":"2.1.0","audience":"general","domains":["example.org"],"capabilities":["search","detail"]}"""

    private suspend fun graph(): TestGraph {
        val l = testGraph()
        l.prefs.set(KeptLanguagesPref, "pt-BR")
        l.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("example.org"))
        return l
    }

    @Test fun theHostSeedsRawVariantsThenChoosesAndKeepsCachedDescriptions() = runBlocking<Unit> {
        val l = graph()
        val page = l.sourceCalls.callSource("a.ext") { it.search("q") }
        assertEquals(listOf("Original", "Other translated"), page.items.map { it.title })
        assertEquals("Translated", l.db.textVariants().get("a.ext", "v", "en")?.title)
        assertEquals("Original", l.db.textVariants().get("a.ext", "v", "pt-BR")?.title)
        assertEquals("Other translated", l.db.textVariants().get("a.ext", "w", "en")?.title)
        assertEquals("Other original", l.db.textVariants().get("a.ext", "w", "ja")?.title)

        val detail = l.sourceCalls.callSource("a.ext") { it.detail("v") }
        assertEquals("Original", detail.item.title)
        assertEquals("Original description", detail.description)
        assertEquals("Translated description", l.db.textVariants().get("a.ext", "v", "en")?.description)
        assertEquals("Original description", l.db.textVariants().get("a.ext", "v", "pt-BR")?.description)

        l.sourceCalls.callSource("a.ext") { it.search("q") }
        assertEquals("Translated description", l.db.textVariants().get("a.ext", "v", "en")?.description)
        assertEquals("Original description", l.db.textVariants().get("a.ext", "v", "pt-BR")?.description)
    }

    @Test fun localizedTextCachesOnlyNonNullAnswers() = runBlocking<Unit> {
        val l = graph()
        assertEquals(LocalizedText("v|ja|1", "D1"), l.sourceCalls.localizedText("a.ext", "v", "ja"))
        assertEquals(LocalizedText("v|ja|1", "D1"), l.sourceCalls.localizedText("a.ext", "v", "ja"))
        assertEquals("v|ja|1", l.db.textVariants().get("a.ext", "v", "ja")?.title)
        assertEquals("D1", l.db.textVariants().get("a.ext", "v", "ja")?.description)

        assertNull(l.sourceCalls.localizedText("a.ext", "v", "fr"))
        assertNull(l.db.textVariants().get("a.ext", "v", "fr"))
    }
}
