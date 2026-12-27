package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TranslationProviderTest {
    private val local = TranslationEndpoint("http://127.0.0.1:11434/v1/", "model")
    private val cloud = TranslationEndpoint("https://example.org/v1", "model", allowExternal = true)
    private val request = TranslationRequest("Bonjour", "fr", "pt-BR")

    @Test
    fun disabledUntilConfiguredAndNoImplicitCloud() = runTest {
        val provider = testGraph().koin.get<TranslationProvider>()
        assertNull(provider.translate(request))
        assertFailsWith<IllegalArgumentException> { provider.configure(cloud.copy(allowExternal = false)) }
        assertFailsWith<IllegalArgumentException> { provider.configure(cloud.copy(baseUrl = "http://example.org")) }
        assertFailsWith<IllegalArgumentException> { provider.configure(cloud.copy(baseUrl = "https://key@example.org")) }
        assertFailsWith<IllegalArgumentException> { provider.configure(cloud.copy(baseUrl = "https://example.org?key=x")) }
        assertFailsWith<IllegalStateException> { provider.configure(cloud, "Office", "test-token") }
        assertNull(provider.configuration())
    }

    @Test
    fun providerNameSurvivesConfiguration() = runTest {
        val provider = testGraph().koin.get<TranslationProvider>()
        provider.configure(local.copy(name = "Home"))
        assertEquals("Home", provider.configuration()?.endpoint?.name)
    }

    @Test
    fun localTranslationRefusesAnAppProxy() = runTest {
        val http = HttpClient(MockEngine { throw AssertionError("Local text must never reach a proxy") })
        val graph = testGraph(http)
        val provider = graph.koin.get<TranslationProvider>()
        provider.configure(local)
        graph.koin.get<AppNetwork>().apply(NetworkSettings(proxy = ProxySetting(ProxyType.HTTP, "example.org", 8080)))
        assertNull(provider.translate(request))
        http.close()
    }

    @Test
    fun keylessOllamaAndCredentialRotationKeepSeparateAttribution() = runTest {
        val seen = mutableListOf<String?>()
        val http = HttpClient(MockEngine) {
            followRedirects = false
            engine {
                dispatcher = UnconfinedTestDispatcher(testScheduler)
                addHandler { req ->
                    seen += req.headers[HttpHeaders.Authorization]
                    assertEquals("/v1/chat/completions", req.url.encodedPath)
                    respond("""{"model":"resolved","choices":[{"message":{"content":"Olá"}}]}""")
                }
            }
        }
        val provider = testGraph(http, secretVault = FakeSecretVault()).koin.get<TranslationProvider>()
        provider.configure(local)
        assertNull(assertNotNull(provider.translate(request)).provider.credentialVersion)
        provider.configure(cloud, "Office", "first-token")
        val result = assertNotNull(provider.translate(request))
        assertEquals("Olá", result.text)
        assertEquals("resolved", result.model)
        assertEquals("Office", result.provider.alias)
        val version = assertNotNull(result.provider.credentialVersion)
        assertEquals(version, provider.configuration()?.credentialVersion)
        provider.configure(cloud, "Office", "second-token")
        assertNotEquals(version, assertNotNull(provider.translate(request)).provider.credentialVersion)
        provider.disable()
        assertNull(provider.translate(request))
        assertEquals(listOf(null, "Bearer first-token", "Bearer second-token"), seen)
        http.close()
    }

    @Test
    fun badRepliesAndTimeoutsFailClosedAndCancellationPropagates() = runTest {
        var calls = 0
        val http = HttpClient(MockEngine) {
            followRedirects = false
            engine {
                dispatcher = UnconfinedTestDispatcher(testScheduler)
                addHandler {
                    when (++calls) {
                        1 -> respond("invalid")
                        2 -> respond("unavailable", HttpStatusCode.ServiceUnavailable)
                        3 -> respond("""{"choices":[]}""")
                        4 -> awaitCancellation()
                        else -> throw CancellationException("cancelled")
                    }
                }
            }
        }
        val provider = testGraph(http).koin.get<TranslationProvider>()
        provider.configure(local)
        repeat(4) { assertNull(provider.translate(request)) }
        assertFailsWith<CancellationException> { provider.translate(request) }
        http.close()
    }
}
