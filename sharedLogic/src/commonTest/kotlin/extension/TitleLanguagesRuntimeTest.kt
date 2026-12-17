package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** API 2.1.0: `localizedText` and the `keptLanguages` global (ADR 0026). */
class TitleLanguagesRuntimeTest {
    private val olderBundle = "globalThis.extension = { search: () => ({ items: [] }) };"

    private suspend fun rt(c: String) = ExtensionRuntime.load(VerifiedExtension(manifest(), c), { error("no http") }, MemoryStore())

    @Test fun localizedTextPassesTheItemAndLanguageAndDecodesTheResult() = runTest {
        val bundle = """
        globalThis.extension = {
          async localizedText(itemId, language) {
            if (language === "ja") return null;
            if (language === "fr") return;
            if (language === "en") return { title: itemId + "|" + language };
            return { title: itemId + "|" + language, description: "Translated description" };
          },
        };
        """
        rt(bundle).use {
            assertTrue(it.hasLocalizedText())
            assertEquals(LocalizedText("v|pt-BR", "Translated description"), it.localizedText("v", "pt-BR"))
            assertEquals(LocalizedText("v|en"), it.localizedText("v", "en"))
            assertNull(it.localizedText("v", "ja"))
            assertNull(it.localizedText("v", "fr"))
        }
    }

    @Test fun localizedTextIsAbsentFromOlderBundles() = runTest {
        rt(olderBundle).use {
            assertFalse(it.hasLocalizedText())
            assertNull(it.localizedText("v", "en"))
        }
    }

    @Test fun localizedSeriesTextPassesTheSeriesAndLanguageAndDecodesTheResult() = runTest {
        val bundle = """
        globalThis.extension = {
          async localizedSeriesText(seriesId, language) {
            if (language === "ja") return null;
            if (language === "fr") return;
            if (language === "en") return { title: seriesId + "|" + language };
            return { title: seriesId + "|" + language, description: "Translated description" };
          },
        };
        """
        rt(bundle).use {
            assertTrue(it.hasLocalizedSeriesText())
            assertEquals(LocalizedText("s|pt-BR", "Translated description"), it.localizedSeriesText("s", "pt-BR"))
            assertEquals(LocalizedText("s|en"), it.localizedSeriesText("s", "en"))
            assertNull(it.localizedSeriesText("s", "ja"))
            assertNull(it.localizedSeriesText("s", "fr"))
        }
    }

    @Test fun localizedSeriesTextIsAbsentFromOlderBundles() = runTest {
        rt(olderBundle).use {
            assertFalse(it.hasLocalizedSeriesText())
            assertNull(it.localizedSeriesText("s", "en"))
        }
    }

    @Test fun onSeriesHookWrapsTheSeriesResult() = runTest {
        val bundle = """
        globalThis.extension = {
          series(id) { return { id, title: "raw", url: "https://example.org/s/" + id }; },
        };
        """
        rt(bundle).use {
            it.onSeries = { series -> series.copy(title = "chosen:" + series.title) }
            assertEquals("chosen:raw", it.series("s").title)
        }
    }

    private val languageBundle = """
    globalThis.extension = {
      series(id) {
        const writable = Object.getOwnPropertyDescriptor(globalThis, "keptLanguages").writable;
        return {
          id, url: "u",
          title: JSON.stringify(keptLanguages) + "|" + Object.isFrozen(keptLanguages) + "|" + writable,
          description: readingLanguages.join(","),
        };
      },
    };
    """

    @Test fun keptLanguagesDefaultsToAnEmptyFrozenArray() = runTest {
        rt(languageBundle).use {
            assertEquals("[]|true|false", it.series("s").title)
        }
    }

    @Test fun keptLanguagesIsReadOnlyAndIndependentOfTheReadingLanguagesOverride() = runTest {
        ExtensionRuntime.load(
            VerifiedExtension(manifest(), languageBundle),
            { error("no http") },
            MemoryStore(),
            filter = ContentFilter(readingLanguages = listOf("en")),
            keptLanguages = listOf("pt-BR", "ja"),
        ).use {
            val overridden = it.series("s", languages = listOf("es-419"))
            val defaults = it.series("s")
            assertEquals("""["pt-BR","ja"]|true|false""", overridden.title)
            assertEquals(overridden.title, defaults.title)
            assertEquals("es-419", overridden.description)
            assertEquals("en", defaults.description)
        }
    }
}
