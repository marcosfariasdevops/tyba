package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** ADR 0026: the chip's select loads a variant into its per-item state, restores the pick and keeps the text on a null answer. */
class TitleLanguagesUseCaseTest {
    private fun item(textLanguage: String? = "en") = Item(
        "v",
        ContentType.VIDEO,
        "Translated",
        "https://example.org/v",
        originalTitle = "Original",
        originalLanguage = "ja",
        textLanguage = textLanguage,
    )

    private fun detail(item: Item) = Detail(item, description = "Translated description", originalDescription = "Original description")

    private fun series(id: String = "m") = Series(
        id = id,
        title = "Translated",
        url = "https://example.org/$id",
        description = "Translated description",
        originalTitle = "Original",
        originalLanguage = "ja",
        textLanguage = "en",
        originalDescription = "Original description",
        textLanguages = listOf("fr", "de"),
    )

    @Test fun selectLoadsThePickedVariantIntoTheState() = runTest {
        val calls = mutableListOf<String>()
        val useCase = TitleLanguagesUseCase({ _, _, language ->
            calls += language
            LocalizedText("T-$language", "D-$language")
        })
        val base = item()
        useCase.choices("s", base, detail(base), listOf("ja", "en"))
        val key = titleLanguageKey("s", "v")
        useCase.select(key, "fr")
        val state = useCase.state(key).value
        assertEquals("fr", state.pick)
        assertEquals(LocalizedText("T-fr", "D-fr"), state.text)
        assertFalse(state.loading)
        assertNull(state.failure)
        assertEquals(listOf("fr"), calls)
    }

    @Test fun selectKeepsTheTextAndRestoresThePickWhenThereIsNoVariant() = runTest {
        val useCase = TitleLanguagesUseCase({ _, _, language ->
            if (language == "fr") LocalizedText("French title", "French description") else null
        })
        val base = item()
        useCase.choices("s", base, detail(base), listOf("ja", "en"))
        val key = titleLanguageKey("s", "v")
        useCase.select(key, "fr")
        useCase.select(key, "xx")
        val state = useCase.state(key).value
        assertEquals("fr", state.pick)
        assertEquals("fr", useCase.picked(key).value)
        assertEquals(LocalizedText("French title", "French description"), state.text)
        assertEquals("xx", state.failure)
        assertFalse(state.loading)
    }

    @Test fun selectReturnsTheSentTextWithoutCallingTheSource() = runTest {
        val calls = mutableListOf<String>()
        val useCase = TitleLanguagesUseCase({ _, _, language ->
            calls += language
            LocalizedText("T-$language", "D-$language")
        })
        val base = item(textLanguage = "en")
        useCase.choices("s", base, detail(base), listOf("ja", "en"))
        val key = titleLanguageKey("s", "v")
        useCase.select(key, "en")
        val state = useCase.state(key).value
        assertEquals("en", state.pick)
        assertEquals(LocalizedText("Translated", "Translated description"), state.text)
        assertEquals(emptyList<String>(), calls)
    }

    @Test fun statesAreKeyedBySourceAndItemId() = runTest {
        val useCase = TitleLanguagesUseCase({ source, _, language -> LocalizedText("$source-$language", null) })
        val base = item()
        useCase.choices("a", base, null, listOf("ja", "en"))
        useCase.choices("b", base, null, listOf("ja", "en"))
        val aKey = titleLanguageKey("a", "v")
        val bKey = titleLanguageKey("b", "v")
        useCase.select(aKey, "fr")
        assertEquals("a-fr", useCase.state(aKey).value.text?.title)
        assertNull(useCase.state(bKey).value.text)
        useCase.select(bKey, "fr")
        assertEquals("b-fr", useCase.state(bKey).value.text?.title)
        assertEquals("a-fr", useCase.state(aKey).value.text?.title)
    }

    @Test fun aFetcherThatThrowsLeavesTheTextAndReportsTheLanguage() = runTest {
        val useCase = TitleLanguagesUseCase({ _, _, _ -> error("network down") })
        val base = item()
        useCase.choices("s", base, detail(base), listOf("ja", "en"))
        val key = titleLanguageKey("s", "v")
        useCase.select(key, "fr")
        val state = useCase.state(key).value
        assertEquals("fr", state.failure)
        assertFalse(state.loading)
        assertNull(state.text)
    }

    @Test fun aCancelledFetchIsNotSwallowed() = runTest {
        val useCase = TitleLanguagesUseCase({ _, _, _ -> throw CancellationException("left the page") })
        val base = item()
        useCase.choices("s", base, detail(base), listOf("ja", "en"))
        assertFailsWith<CancellationException> { useCase.select(titleLanguageKey("s", "v"), "fr") }
    }

    @Test fun aCardPickLoadsItsTextWhenTheDetailSelectsIt() = runTest {
        val useCase = TitleLanguagesUseCase({ _, _, language -> LocalizedText("T-$language", "D-$language") })
        val base = item()
        useCase.choices("s", base, detail(base), listOf("en"))
        val key = titleLanguageKey("s", "v")
        useCase.select(key, "fr")
        useCase.pickTitle(key, "ja", "Original")
        useCase.select(key, "ja")
        val state = useCase.state(key).value
        assertEquals("ja", state.pick)
        assertEquals(LocalizedText("Original", "Original description"), state.text)
        assertEquals("ja", state.loadedLanguage)
    }

    @Test fun aSlowFetchOvertakenByALaterPickLeavesTheLaterTitle() = runTest {
        val gate = CompletableDeferred<Unit>()
        val useCase = TitleLanguagesUseCase({ _, _, language ->
            if (language == "fr") gate.await()
            LocalizedText("T-$language", null)
        })
        val base = item()
        useCase.choices("s", base, detail(base), listOf("en"))
        val key = titleLanguageKey("s", "v")
        val slow = launch(start = CoroutineStart.UNDISPATCHED) { useCase.select(key, "fr") }
        useCase.select(key, "de")
        gate.complete(Unit)
        slow.join()
        assertEquals("de", useCase.state(key).value.pick)
        assertEquals("T-de", useCase.pickedTitle(key).value)
    }

    @Test fun aCardPickDuringALoadStopsTheSpinner() = runTest {
        val gate = CompletableDeferred<Unit>()
        val useCase = TitleLanguagesUseCase({ _, _, language ->
            gate.await()
            LocalizedText("T-$language", null)
        })
        val base = item()
        useCase.choices("s", base, detail(base), listOf("en"))
        val key = titleLanguageKey("s", "v")
        val slow = launch(start = CoroutineStart.UNDISPATCHED) { useCase.select(key, "fr") }
        useCase.pickTitle(key, "ja", "Original")
        assertFalse(useCase.state(key).value.loading)
        gate.complete(Unit)
        slow.join()
        assertEquals("ja", useCase.state(key).value.pick)
    }

    @Test fun aCardPickWhoseTextFailsClearsTheCardTitle() = runTest {
        val useCase = TitleLanguagesUseCase({ _, _, _ -> null })
        val base = item()
        useCase.choices("s", base, detail(base), listOf("en"))
        val key = titleLanguageKey("s", "v")
        useCase.pickTitle(key, "fr", "Titre")
        useCase.select(key, "fr")
        assertNull(useCase.state(key).value.pick)
        assertNull(useCase.pickedTitle(key).value)
    }

    @Test fun aFailedCardPickWithNoPickLeftDropsTheEarlierText() = runTest {
        val useCase = TitleLanguagesUseCase({ _, _, language -> if (language == "de") LocalizedText("T-de", "D-de") else null })
        val base = item()
        useCase.choices("s", base, detail(base), listOf("en"))
        val key = titleLanguageKey("s", "v")
        useCase.select(key, "de")
        useCase.pickTitle(key, "fr", "Titre")
        useCase.select(key, "fr")
        val state = useCase.state(key).value
        assertNull(state.pick)
        assertNull(state.text)
        assertNull(state.loadedLanguage)
    }

    @Test fun seriesChoicesCycleOriginalAndSentWithoutCallingTheSource() = runTest {
        val calls = mutableListOf<String>()
        val useCase = TitleLanguagesUseCase({ _, _, language ->
            calls += language
            LocalizedText("T-$language", null)
        })
        val s = series()
        assertEquals(listOf("ja", "en"), useCase.choices("s", s, listOf("ja", "en")))
        val key = titleLanguageKey("s", "series:m")
        useCase.select(key, "ja")
        assertEquals(LocalizedText("Original", "Original description"), useCase.state(key).value.text)
        useCase.select(key, "en")
        assertEquals(LocalizedText("Translated", "Translated description"), useCase.state(key).value.text)
        assertEquals(emptyList(), calls)
    }

    @Test fun seriesKeyIsSeparateFromAnItemWithTheSameId() = runTest {
        val useCase = TitleLanguagesUseCase({ _, itemId, language -> LocalizedText("$itemId-$language", null) })
        val base = item()
        val s = series(id = base.id)
        useCase.choices("s", base, detail(base), listOf("ja", "en"))
        useCase.choices("s", s, listOf("ja", "en"))
        val itemKey = titleLanguageKey("s", "v")
        val seriesKey = titleLanguageKey("s", "series:v")
        useCase.select(itemKey, "fr")
        useCase.select(seriesKey, "de")
        assertEquals("v-fr", useCase.state(itemKey).value.text?.title)
        assertEquals("series:v-de", useCase.state(seriesKey).value.text?.title)
    }

    @Test fun seriesMoreLanguagesFetchThroughLocalizedSeriesText() = runBlocking<Unit> {
        val graph = testGraph()
        val manifest = """{"id":"a.ext","name":"A","version":"1.0.0","minApi":"2.2.0","audience":"general","domains":["a.test"],"capabilities":["detail"]}"""
        val code = """
            globalThis.extension = {
              async localizedText(itemId, language) { return { title: "item:" + itemId + ":" + language, description: null }; },
              async localizedSeriesText(seriesId, language) { return { title: "series:" + seriesId + ":" + language, description: "Series description" }; }
            };
        """.trimIndent()
        graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("a.test"))
        val useCase = TitleLanguagesUseCase(graph.sourceCalls)
        useCase.choices("a.ext", series(), listOf("ja", "en"))
        val key = titleLanguageKey("a.ext", "series:m")
        useCase.select(key, "fr")
        val state = useCase.state(key).value
        assertEquals("series:m:fr", state.text?.title)
        assertEquals("Series description", state.text?.description)
    }

    @Test fun aSeriesWithoutTheNewFieldsHasNoChoices() {
        val useCase = TitleLanguagesUseCase({ _, _, _ -> null })
        assertEquals(emptyList(), useCase.choices("s", Series("m", "Plain", "https://example.org/m"), emptyList()))
    }
}
