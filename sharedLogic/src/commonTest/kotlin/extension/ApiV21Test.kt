package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.extensionapi.SourceSpec
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiV21Test {
    @Test fun minApi() {
        requireLoadable(manifest())
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "3.0.0")) }
    }

    @Test fun aSourceListOverridesTheManifestsAndUnknownIdsAreDropped() {
        val m = manifest().copy(
            commentSorts = listOf("top", "newest", "spicy"),
            sources = listOf(SourceSpec("a", "A"), SourceSpec("b", "B", commentSorts = listOf("newest")), SourceSpec("c", "C", commentSorts = emptyList())),
        )
        assertEquals(listOf(CommentSort.TOP, CommentSort.NEWEST), m.commentSortsOf("a"))
        assertEquals(listOf(CommentSort.NEWEST), m.commentSortsOf("b"))
        assertEquals(emptyList(), m.commentSortsOf("c"))
    }

    private val code = "globalThis.extension = { comments: (id, cursor, sort, source) => ({ items: [{ id: \"c\", text: id + \"|\" + cursor + \"|\" + sort + \"|\" + source }] }) };"
    private val oldCode = "globalThis.extension = { comments: (id, cursor, source) => ({ items: [{ id: \"c\", text: id + \"|\" + cursor + \"|\" + source }] }) };"

    private suspend fun rt(c: String, sorts: List<String>, sources: List<SourceSpec> = emptyList(), sourceId: String? = null) = ExtensionRuntime.load(
        VerifiedExtension(manifest().copy(commentSorts = sorts, sources = sources), c),
        { error("no http") },
        MemoryStore(),
        sourceId = sourceId,
    )

    @Test fun theChosenOrderIsPassedBeforeTheSource() = runTest {
        rt(code, listOf("top", "newest"), listOf(SourceSpec("main", "Main"))).use {
            assertEquals(listOf(CommentSort.TOP, CommentSort.NEWEST), it.commentSorts())
            assertEquals("v|null|newest|main", it.comments("v", null, CommentSort.NEWEST)!!.items.single().text)
            assertEquals("v|p2|null|main", it.comments("v", "p2")!!.items.single().text)
        }
    }

    @Test fun anExtensionWithoutOrdersGetsNoSortArgument() = runTest {
        rt(oldCode, emptyList(), listOf(SourceSpec("main", "Main"))).use {
            assertEquals(emptyList(), it.commentSorts())
            assertEquals("v|null|main", it.comments("v", null, CommentSort.NEWEST)!!.items.single().text)
        }
    }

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
        rt(bundle, emptyList()).use {
            assertTrue(it.hasLocalizedText())
            assertEquals(LocalizedText("v|pt-BR", "Translated description"), it.localizedText("v", "pt-BR"))
            assertEquals(LocalizedText("v|en"), it.localizedText("v", "en"))
            assertNull(it.localizedText("v", "ja"))
            assertNull(it.localizedText("v", "fr"))
        }
    }

    @Test fun localizedTextIsAbsentFromOlderBundles() = runTest {
        rt(oldCode, emptyList()).use {
            assertFalse(it.hasLocalizedText())
            assertNull(it.localizedText("v", "en"))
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
        rt(languageBundle, emptyList()).use {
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
