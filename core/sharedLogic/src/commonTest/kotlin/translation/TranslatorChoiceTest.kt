package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField.DESCRIPTION
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField.SUBTITLE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField.TITLE
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** docs/library.md#translation-providers: who translates each kind of text, and what is kept of the one provider that earlier versions had for all of them. */
class TranslatorChoiceTest {
    private val home = ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1")
    private val spare = home.copy(name = "Spare", baseUrl = "http://127.0.0.2:11434/v1")

    private val TestGraph.providers: TranslationProviders get() = get()

    private suspend fun TestGraph.save(draft: ProviderDraft): String = assertIs<ProviderSave.Saved>(providers.save(draft)).id

    /** The kinds of text of each provider that has any. */
    private suspend fun TestGraph.chosen(): Map<String, Set<TranslatedField>> = providers.saved.first().filter { it.inUse }.associate { it.name to it.translates }

    /** The rows of who translates and when, by the end of their key. */
    private suspend fun TestGraph.rows(): Map<String, String> = db.settings().list().associate { it.key.removePrefix("device.translation.") to it.value }.filterKeys { it.startsWith("titles") || it.startsWith("descriptions") || it == "inUse" }

    /** Home and Spare, with the rows an earlier version left: [inUse] for everything, and the modes. */
    private suspend fun earlier(titles: String, descriptions: String, inUse: (home: String, spare: String) -> String = { it, _ -> it }): Pair<TestGraph, Pair<String, String>> {
        val graph = testGraph()
        val ids = graph.save(home) to graph.save(spare)
        TranslatedField.entries.forEach { graph.prefs.set(it.provider, "") }
        graph.prefs.set(TranslationInUsePref, inUse(ids.first, ids.second))
        graph.prefs.set(AiTitlesPref, titles)
        graph.prefs.set(AiDescriptionsPref, descriptions)
        return graph to ids
    }

    private suspend fun TestGraph.end() {
        stop()
        db.close()
    }

    @Test fun theProviderAndTheModesOfAnEarlierVersionAreKept() = runTest {
        val (graph, ids) = earlier("manual", "auto")
        assertEquals(mapOf("Home" to setOf(TITLE, DESCRIPTION)), graph.chosen())
        // reading changes nothing that is stored
        assertEquals(mapOf("inUse" to ids.first, "titles" to "manual", "descriptions" to "auto"), graph.rows())
        graph.providers.choose(ids.second, listOf(TITLE))
        assertEquals(mapOf("Spare" to setOf(TITLE), "Home" to setOf(DESCRIPTION)), graph.chosen())
        assertEquals(mapOf("titles" to "manual", "titles.provider" to ids.second, "descriptions" to "auto", "descriptions.provider" to ids.first), graph.rows())
        graph.end()
    }

    @Test fun whatAnEarlierVersionHadOffStaysOffUntilSomebodyIsChosen() = runTest {
        val (graph, ids) = earlier("off", "manual")
        assertEquals(mapOf("Home" to setOf(DESCRIPTION)), graph.chosen())
        graph.providers.choose(ids.second, listOf(DESCRIPTION), automatic = true)
        assertEquals(mapOf("Spare" to setOf(DESCRIPTION)), graph.chosen())
        assertEquals("off", graph.prefs.prefValue(AiTitlesPref))
        graph.providers.choose(ids.first, listOf(TITLE))
        assertEquals(mapOf("Home" to setOf(TITLE), "Spare" to setOf(DESCRIPTION)), graph.chosen())
        // with nothing said of when, titles go back to how they start
        assertEquals("auto", graph.prefs.prefValue(AiTitlesPref))
        graph.end()
    }

    @Test fun anEarlierVersionWithNoProviderInUseHasNoneNow() = runTest {
        val (graph, ids) = earlier("auto", "manual") { _, _ -> "" }
        assertEquals(emptyMap(), graph.chosen())
        // a third one is not the first, so nothing starts by itself
        graph.save(home.copy(name = "Third"))
        assertEquals(emptyMap(), graph.chosen())
        graph.providers.choose(ids.first)
        assertEquals(mapOf("Home" to TranslatedField.entries.toSet()), graph.chosen())
        graph.end()
    }

    @Test fun theProviderOfAnEarlierVersionLeavesNobodyWhenItIsDeleted() = runTest {
        val (graph, ids) = earlier("auto", "manual")
        graph.providers.delete(ids.first)
        assertEquals(emptyMap(), graph.chosen())
        assertEquals(emptyMap(), graph.rows())
        graph.end()
    }

    @Test fun nobodyIsAChoiceOfItsOwnForEachKind() = runTest {
        val graph = testGraph()
        val id = graph.save(home)
        assertEquals(mapOf("Home" to setOf(TITLE, DESCRIPTION)), graph.chosen())
        graph.providers.choose(null, listOf(TITLE))
        assertEquals(mapOf("Home" to setOf(DESCRIPTION)), graph.chosen())
        graph.providers.choose(null)
        assertEquals(emptyMap(), graph.chosen())
        // the person turned everything off, so another provider does not start by itself
        graph.save(spare)
        assertEquals(emptyMap(), graph.chosen())
        graph.providers.choose(id, listOf(DESCRIPTION), automatic = true)
        assertEquals(mapOf("Home" to setOf(DESCRIPTION)), graph.chosen())
        assertEquals("auto", graph.prefs.prefValue(AiDescriptionsPref))
        graph.end()
    }

    @Test fun oneChoiceForEverythingSetsWhoAndWhenOfEachKind() = runTest {
        val graph = testGraph()
        graph.save(home)
        val id = graph.save(spare)
        graph.providers.choose(null, listOf(DESCRIPTION))
        graph.providers.choose(id, automatic = false)
        assertEquals(mapOf("Spare" to TranslatedField.entries.toSet()), graph.chosen())
        assertEquals(setOf("manual"), TranslatedField.entries.map { graph.prefs.prefValue(it.mode) }.toSet())
        graph.providers.choose("gone", automatic = true)
        assertEquals(mapOf("Spare" to TranslatedField.entries.toSet()), graph.chosen())
        assertEquals("manual", graph.prefs.prefValue(AiTitlesPref))
        graph.end()
    }

    @Test fun aServerAddedAfterTheOnlyOneIsDeletedGetsNeitherCommentsNorSubtitles() = runTest {
        val graph = testGraph()
        graph.providers.choose(graph.save(home), automatic = true)
        graph.providers.delete(graph.providers.saved.first().single().id)
        val id = graph.save(spare)
        // comments and subtitles are still automatic, and nobody picked this server for them
        assertEquals("auto", graph.prefs.prefValue(AiSubtitlesPref))
        assertEquals(mapOf("Spare" to setOf(TITLE, DESCRIPTION)), graph.chosen())
        graph.providers.choose(id, listOf(SUBTITLE))
        assertEquals(mapOf("Spare" to setOf(TITLE, DESCRIPTION, SUBTITLE)), graph.chosen())
        graph.end()
    }

    @Test fun aDeletedProviderLeavesOnlyItsKindsWithNobody() = runTest {
        val graph = testGraph()
        val first = graph.save(home)
        val second = graph.save(spare)
        graph.providers.choose(second, listOf(DESCRIPTION))
        graph.providers.delete(first)
        assertEquals(mapOf("Spare" to setOf(DESCRIPTION)), graph.chosen())
        assertEquals("auto", graph.prefs.prefValue(AiTitlesPref))
        graph.end()
    }
}
