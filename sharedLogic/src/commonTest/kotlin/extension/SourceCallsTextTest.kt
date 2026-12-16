package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** ADR 0026: the host seeds and caches the source's text variants, chooses what the user reads and caches localizedText. */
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
          },
          async series(id) {
            if (id === "plain") return { id, title: "Plain series", url: "https://example.org/series/plain" };
            return {
              id, title: "Translated series", url: "https://example.org/series/" + id,
              description: "Translated series description",
              originalTitle: "Original series", originalLanguage: "pt-BR", textLanguage: "en", originalDescription: "Original series description"
            };
          },
          async localizedSeriesText(seriesId, language) {
            if (language === "fr") return null;
            const n = Number(store.get("sn") ?? 0) + 1;
            store.set("sn", String(n));
            return { title: "series|" + seriesId + "|" + language + "|" + n, description: "SD" + n };
          },
          async posts(id, cursor) {
            return { items: [{ id: "p", url: "https://example.org/p", video: { id: "v", type: "video", title: "Translated", url: "https://example.org/v", originalTitle: "Original", originalLanguage: "pt-BR", textLanguage: "en" } }] };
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
        assertEquals("Translated", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "en")?.title)
        assertEquals("Original", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "pt-BR")?.title)
        assertEquals("Other translated", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "w", "en")?.title)
        assertEquals("Other original", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "w", "ja")?.title)

        val detail = l.sourceCalls.callSource("a.ext") { it.detail("v") }
        assertEquals("Original", detail.item.title)
        assertEquals("Original description", detail.description)
        assertEquals("Translated description", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "en")?.description)
        assertEquals("Original description", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "pt-BR")?.description)

        l.sourceCalls.callSource("a.ext") { it.search("q") }
        assertEquals("Translated description", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "en")?.description)
        assertEquals("Original description", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "pt-BR")?.description)
    }

    @Test fun cachedVariantsReturnsEveryVariantOfOneItemFromOneQuery() = runBlocking<Unit> {
        val l = graph()
        l.db.textVariants().upsert(TextVariant("a.ext", "v", "en", "Translated", fetchedAtMillis = 0))
        l.db.textVariants().upsert(TextVariant("a.ext", "v", "pt-BR", "Original", fetchedAtMillis = 0))
        l.db.textVariants().upsert(TextVariant("a.ext", "w", "en", "Other translated", fetchedAtMillis = 0))
        assertEquals(setOf("en", "pt-BR"), l.sourceCalls.cachedVariants("a.ext", "v").map { it.language }.toSet())
        assertEquals(emptyList(), l.sourceCalls.cachedVariants("a.ext", "missing"))
    }

    @Test fun localizedTextCachesOnlyNonNullAnswers() = runBlocking<Unit> {
        val l = graph()
        assertEquals(LocalizedText("v|ja|1", "D1"), l.sourceCalls.localizedText("a.ext", "v", "ja"))
        assertEquals(LocalizedText("v|ja|1", "D1"), l.sourceCalls.localizedText("a.ext", "v", "ja"))
        assertEquals("v|ja|1", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "ja")?.title)
        assertEquals("D1", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "ja")?.description)

        assertNull(l.sourceCalls.localizedText("a.ext", "v", "fr"))
        assertNull(l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "fr"))
    }

    @Test fun forEachOfSourcePreparesTheRuntimeSoItsItemsAreChosen() = runBlocking<Unit> {
        val l = graph()
        val titles = mutableListOf<String>()
        var outcome: CallOutcome? = null
        l.sourceCalls.forEachOfSource("a.ext", listOf("q"), onOutcome = { _, o -> outcome = o }) { rt, query ->
            titles += rt.search(query).items.map { it.title }
        }
        assertEquals(CallOutcome.Ok, outcome)
        assertEquals(listOf("Original", "Other translated"), titles)
    }

    @Test fun postsRunTheirEmbeddedItemThroughTheHook() = runBlocking<Unit> {
        val l = graph()
        val post = l.sourceCalls.callSource("a.ext") { it.posts("c") }.items.single()
        assertEquals("Original", post.video?.title)
        assertEquals("Original", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "pt-BR")?.title)
        assertEquals("Translated", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "v", "en")?.title)
    }

    @Test fun seriesHeadersAreSeededUnderTheirOwnKeyThenChosen() = runBlocking<Unit> {
        val l = graph()
        val series = l.sourceCalls.callSource("a.ext") { it.series("s1") }
        assertEquals("Original series", series.title)
        assertEquals("Original series description", series.description)
        assertEquals("pt-BR", series.textLanguage)
        assertEquals("Translated series", l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "s1", "en")?.title)
        assertEquals("Translated series description", l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "s1", "en")?.description)
        assertEquals("Original series", l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "s1", "pt-BR")?.title)
        assertEquals("Original series description", l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "s1", "pt-BR")?.description)
        assertNull(l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "s1", "en"))
    }

    @Test fun seriesWithoutTheNewFieldsIsUnchangedAndSeedsNothing() = runBlocking<Unit> {
        val l = graph()
        val series = l.sourceCalls.callSource("a.ext") { it.series("plain") }
        assertEquals("Plain series", series.title)
        assertNull(l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "plain", "en"))
        assertEquals(emptyList(), l.sourceCalls.cachedVariants("a.ext", "plain", TextVariantKind.SERIES))
    }

    @Test fun localizedSeriesTextCachesOnlyNonNullAnswersUnderTheSeriesKey() = runBlocking<Unit> {
        val l = graph()
        assertEquals(LocalizedText("series|s1|ja|1", "SD1"), l.sourceCalls.localizedSeriesText("a.ext", "s1", "ja"))
        assertEquals(LocalizedText("series|s1|ja|1", "SD1"), l.sourceCalls.localizedSeriesText("a.ext", "s1", "ja"))
        assertEquals("series|s1|ja|1", l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "s1", "ja")?.title)
        assertEquals("SD1", l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "s1", "ja")?.description)

        assertNull(l.sourceCalls.localizedSeriesText("a.ext", "s1", "fr"))
        assertNull(l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "s1", "fr"))
        assertNull(l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "s1", "ja"))
    }

    @Test fun anItemWithTheSeriesPrefixAndASeriesWithThatIdKeepSeparateVariants() = runBlocking<Unit> {
        val l = graph()
        assertEquals(LocalizedText("series:42|ja|1", "D1"), l.sourceCalls.localizedText("a.ext", "series:42", "ja"))
        assertEquals(LocalizedText("series|42|ja|1", "SD1"), l.sourceCalls.localizedSeriesText("a.ext", "42", "ja"))
        assertEquals("series:42|ja|1", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "series:42", "ja")?.title)
        assertEquals("series|42|ja|1", l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "42", "ja")?.title)
        assertNull(l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "series:42", "ja"))
        assertNull(l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "42", "ja"))
        assertEquals(listOf("series:42"), l.sourceCalls.cachedVariants("a.ext", "series:42").map { it.itemId })
        assertEquals(listOf("42"), l.sourceCalls.cachedVariants("a.ext", "42", TextVariantKind.SERIES).map { it.itemId })

        val series = l.sourceCalls.callSource("a.ext") { it.series("42") }
        assertEquals("Original series", series.title)
        assertEquals("Translated series", l.db.textVariants().get("a.ext", TextVariantKind.SERIES, "42", "en")?.title)
        assertEquals("series:42|ja|1", l.db.textVariants().get("a.ext", TextVariantKind.ITEM, "series:42", "ja")?.title)
    }
}
