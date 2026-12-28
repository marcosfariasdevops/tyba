package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** docs/library.md#translation-providers: what else than a translation the provider in use is asked, in the same budget. */
class AiAssistantTest {
    private val home = ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1")

    /** Each request's messages, as "role: content". */
    private val sent = mutableListOf<List<String>>()
    private var status = HttpStatusCode.OK

    private fun TestScope.graph(): TestGraph = testGraph(
        HttpClient(MockEngine) {
            followRedirects = false
            engine {
                dispatcher = UnconfinedTestDispatcher(testScheduler)
                addHandler { request ->
                    val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
                    sent += body.getValue("messages").jsonArray.map { it.jsonObject }.map { "${it.getValue("role").jsonPrimitive.content}: ${it.getValue("content").jsonPrimitive.content}" }
                    respond("""{"choices":[{"message":{"content":" {} "}}]}""", status)
                }
            }
        },
    )

    private suspend fun TestGraph.end() {
        stop()
        db.close()
    }

    private val TestGraph.assistant: AiAssistant get() = get()

    private suspend fun PrefStore.spent(): Int = translationCount(prefValue(AiUsagePref))

    @Test fun nothingIsAskedWhileAiIsOffOrNoProviderIsReady() = runTest {
        val graph = graph()
        val none = AiAnswer.Failed(TranslationFailure.NO_ANSWER)
        graph.prefs.set(AiEnabledPref, true)
        assertNull(graph.assistant.provider.first())
        assertEquals(none, graph.assistant.ask("rules", "sentence"))
        graph.get<TranslationProviders>().save(home)
        graph.prefs.set(AiEnabledPref, false)
        assertNull(graph.assistant.provider.first { it == null })
        assertEquals(none, graph.assistant.ask("rules", "sentence"))
        assertEquals(emptyList(), sent)
        assertEquals(0, graph.prefs.spent())
        graph.end()
    }

    @Test fun aRequestTellsTheTaskApartFromTheWordsAndCountsLikeATranslation() = runTest {
        val graph = graph()
        graph.prefs.set(AiEnabledPref, true)
        graph.get<TranslationProviders>().save(home)
        assertEquals("Home", graph.assistant.provider.first { it != null })
        assertEquals(AiAnswer.Text("{}"), graph.assistant.ask("rules", "sentence"))
        assertEquals(listOf(listOf("system: rules", "user: sentence")), sent)
        assertEquals(1, graph.prefs.spent())
        assertEquals(listOf("Home" to 1), graph.get<TranslationUsage>().lastDays().first().map { it.provider to it.requests })
        status = HttpStatusCode.ServiceUnavailable
        assertEquals(AiAnswer.Failed(TranslationFailure.NO_ANSWER), graph.assistant.ask("rules", "sentence"))
        assertEquals(ProviderProblem.REFUSED, graph.get<TranslationProviders>().saved.first().single().health?.problem)
        graph.prefs.set(AiDailyLimitPref, "2")
        assertEquals(AiAnswer.Failed(TranslationFailure.LIMIT), graph.assistant.ask("rules", "sentence"))
        assertEquals(2, sent.size)
        graph.end()
    }
}
