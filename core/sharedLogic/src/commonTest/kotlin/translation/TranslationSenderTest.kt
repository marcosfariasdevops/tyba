package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranslationSenderTest {
    private val home = ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1/", model = "m1", modelName = "Model 1")
    private val cloud = ProviderDraft(name = "Router", baseUrl = "https://example.org/v1", model = "m1", external = true, key = KeyDraft("Office", "first-token"))
    private val request = TranslationRequest("Bonjour", "fr", "pt-BR")

    private suspend fun TestGraph.save(draft: ProviderDraft): String = assertIs<ProviderSave.Saved>(get<TranslationProviders>().save(draft)).id

    private suspend fun TestGraph.provider(id: String): SavedProvider = get<TranslationProviders>().saved.first().single { it.id == id }

    private suspend fun TestGraph.translate(): TranslationResult? = (get<TranslationSender>().attempt(request, TranslatedField.TITLE) as? TranslationAnswer.Translated)?.result

    private suspend fun TestGraph.end() {
        stop()
        db.close()
    }

    @Test fun nothingIsSentWithoutAProviderThatIsReady() = runTest {
        val graph = testGraph(HttpClient(MockEngine { throw AssertionError("Nothing may be sent") }), secretVault = FakeSecretVault())
        val providers = graph.get<TranslationProviders>()
        assertNull(graph.translate())
        val id = graph.save(cloud)
        assertNull(graph.translate())
        providers.allow(id, true)
        providers.removeKey(id)
        assertNull(graph.translate())
        assertEquals("", graph.prefs.prefValue(AiUsagePref))
        assertNull(graph.provider(id).health)
        graph.end()
    }

    @Test fun anOwnServerIsNotAskedThroughAProxy() = runTest {
        val graph = testGraph(HttpClient(MockEngine { throw AssertionError("Local text must never reach a proxy") }))
        val id = graph.save(home)
        graph.get<AppNetwork>().apply(NetworkSettings(proxy = ProxySetting(ProxyType.HTTP, "example.org", 8080)))
        assertNull(graph.translate())
        assertEquals(ProviderProblem.ADDRESS_HIDDEN, graph.provider(id).health?.problem)
        assertEquals("", graph.prefs.prefValue(AiUsagePref))
        graph.end()
    }

    @Test fun eachProviderGetsItsOwnKeyAndEachRequestCounts() = runTest {
        val seen = mutableListOf<String>()
        var reported = "resolved"
        val http = client {
            seen += "${it.url.host} ${it.headers[HttpHeaders.Authorization]}"
            assertEquals("/v1/chat/completions", it.url.encodedPath)
            respond("""{"model":"$reported","choices":[{"message":{"content":"Olá"}}]}""")
        }
        val graph = testGraph(http, secretVault = FakeSecretVault())
        val providers = graph.get<TranslationProviders>()
        val local = graph.save(home)
        assertEquals("resolved", assertNotNull(graph.translate()).model)
        reported = "m1"
        // the model goes by its name for people while the provider says it was the one asked for
        assertEquals("Model 1", assertNotNull(graph.translate()).model)
        val service = graph.save(cloud)
        providers.allow(service, true)
        providers.choose(service)
        val result = assertNotNull(graph.translate())
        assertEquals("Olá", result.text)
        assertEquals(service, result.provider.id)
        providers.replaceKey(service, "second-token")
        assertEquals(2, graph.translate()?.provider?.keyVersion)
        providers.choose(local)
        graph.translate()
        assertEquals(listOf("127.0.0.1 null", "127.0.0.1 null", "example.org Bearer first-token", "example.org Bearer second-token", "127.0.0.1 null"), seen)
        assertEquals(5, translationCount(graph.prefs.prefValue(AiUsagePref)))
        assertEquals(listOf("Home" to 3, "Router" to 2), graph.get<TranslationUsage>().lastDays().first().map { it.provider to it.requests })
        graph.prefs.set(AiDailyLimitPref, "5")
        assertEquals(TranslationFailure.LIMIT, (graph.get<TranslationSender>().attempt(request, TranslatedField.TITLE) as? TranslationAnswer.Failed)?.reason)
        assertNull(graph.provider(local).health?.problem)
        graph.end()
    }

    @Test fun aKeyThatDoesNotOpenIsNotLeftOut() = runTest {
        val vault = FakeSecretVault()
        val graph = testGraph(HttpClient(MockEngine { throw AssertionError("Nothing may be sent") }), secretVault = vault)
        graph.get<TranslationProviders>().allow(graph.save(cloud), true)
        vault.loseKey()
        assertNull(graph.translate())
        graph.end()
    }

    @Test fun eachFailureHasItsReasonAndCancellationPropagates() = runTest {
        val status = mapOf(
            HttpStatusCode.Unauthorized to ProviderProblem.KEY_REJECTED,
            HttpStatusCode.Forbidden to ProviderProblem.KEY_REJECTED,
            HttpStatusCode.PaymentRequired to ProviderProblem.REFUSED,
            HttpStatusCode.TooManyRequests to ProviderProblem.REFUSED,
            HttpStatusCode.ServiceUnavailable to ProviderProblem.REFUSED,
            HttpStatusCode.Found to ProviderProblem.BAD_ANSWER,
            HttpStatusCode.NotFound to ProviderProblem.BAD_ANSWER,
        )
        var answer: suspend MockRequestHandleScope.() -> HttpResponseData = { respond("") }
        val graph = testGraph(client { answer() })
        val id = graph.save(home)
        suspend fun problem(next: suspend MockRequestHandleScope.() -> HttpResponseData): ProviderProblem? {
            answer = next
            assertNull(graph.translate())
            return graph.provider(id).health?.problem
        }
        for ((code, reason) in status) assertEquals(reason, problem { respond("no", code) }, "$code")
        assertEquals(ProviderProblem.MODEL_NOT_FOUND, problem { respond("""{"error":{"message":"model 'm1' not found"}}""", HttpStatusCode.NotFound) })
        assertEquals(ProviderProblem.MODEL_NOT_FOUND, problem { respond("""{"error":{"message":"m1 is not a valid model ID"}}""", HttpStatusCode.BadRequest) })
        assertEquals(ProviderProblem.BAD_ANSWER, problem { respond("""{"error":{"message":"The model wants a prompt"}}""", HttpStatusCode.BadRequest) })
        for (body in listOf("invalid", """{"choices":[]}""", """{"choices":[{"message":{"content":" "}}]}""", "x".repeat(300_000))) assertEquals(ProviderProblem.BAD_ANSWER, problem { respond(body) })
        assertEquals(ProviderProblem.UNREACHABLE, problem { throw IOException("refused") })
        assertEquals(ProviderProblem.UNREACHABLE, problem { awaitCancellation() })
        answer = { throw CancellationException("cancelled") }
        assertFailsWith<CancellationException> { graph.translate() }
        graph.end()
    }

    @Test fun anAnswerToTheKeyOfBeforeSaysNothingOfTheNewOne() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val http = client {
            started.complete(Unit)
            gate.await()
            respond("", HttpStatusCode.Unauthorized)
        }
        val graph = testGraph(http, secretVault = FakeSecretVault())
        val id = graph.save(cloud)
        graph.get<TranslationProviders>().allow(id, true)
        val request = launch { assertNull(graph.translate()) }
        started.await()
        graph.get<TranslationProviders>().replaceKey(id, "second-token")
        gate.complete(Unit)
        request.join()
        assertNull(graph.provider(id).health)
        graph.translate()
        assertEquals(ProviderProblem.KEY_REJECTED, graph.provider(id).health?.problem)
        graph.end()
    }

    @Test fun healthKeepsTheFirstFailureOfARow() = runTest {
        var now = 10L
        var works = false
        val graph = testGraph(client { if (works) respond("""{"choices":[{"message":{"content":"Olá"}}]}""") else respond("", HttpStatusCode.BadGateway) }, clock = { now })
        val id = graph.save(home)
        assertNull(graph.provider(id).health)
        graph.translate()
        now = 20
        graph.translate()
        assertEquals(ProviderHealth(ProviderProblem.REFUSED, 10), graph.provider(id).health)
        works = true
        now = 30
        graph.translate()
        assertEquals(ProviderHealth(null, 30), graph.provider(id).health)
        works = false
        now = 40
        graph.translate()
        assertEquals(ProviderHealth(ProviderProblem.REFUSED, 40), graph.provider(id).health)
        assertTrue(graph.db.settings().list().none { "Bonjour" in it.value })
        graph.end()
    }

    private fun TestScope.client(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) = HttpClient(MockEngine) {
        followRedirects = false
        engine {
            dispatcher = UnconfinedTestDispatcher(testScheduler)
            addHandler { answer(it) }
        }
    }
}
