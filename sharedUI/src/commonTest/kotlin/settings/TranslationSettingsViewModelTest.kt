package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDailyLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationEndpoint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProvider
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranslationSettingsViewModelTest {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    @Test fun configurationAndExplicitConnectionTest() = runTest {
        var requests = 0
        val http = HttpClient(MockEngine) {
            followRedirects = false
            engine {
                dispatcher = UnconfinedTestDispatcher(testScheduler)
                addHandler {
                    requests++
                    respond("""{"model":"resolved","choices":[{"message":{"content":"Hello"}}]}""")
                }
            }
        }
        val graph = testGraph(http, secretVault = FakeSecretVault())
        val model = TranslationSettingsViewModel(graph.get<TranslationProvider>(), graph.db.translationHistory())
        val endpoint = TranslationEndpoint("https://example.org/v1", "model", allowExternal = true)
        model.configure(endpoint, "Office", "first-token")
        model.state.first { it.configuration != null }
        assertEquals(0, requests)
        val version = assertNotNull(model.state.value.configuration?.credentialVersion)
        model.configure(endpoint, "Office", "second-token")
        model.state.first { it.configuration?.credentialVersion != version }
        assertNotEquals(version, model.state.value.configuration?.credentialVersion)
        assertFalse(model.state.value.toString().contains("second-token"))
        model.testConnection()
        model.state.first { !it.testing && it.connection != TranslationConnectionStatus.NotTested }
        assertEquals(1, requests)
        assertEquals(TranslationConnectionStatus.Success, model.state.value.connection)
        model.disable()
        model.state.first { it.configuration == null }
        assertNull(model.state.value.configuration)
        assertEquals(1, requests)
        graph.stop()
        graph.db.close()
        http.close()
    }

    @Test fun filtersPagesAndDeletesHistory() = runTest {
        val graph = testGraph()
        val dao = graph.db.translationHistory()
        repeat(55) { index -> dao.insert(entry(index)) }
        val model = TranslationSettingsViewModel(graph.get<TranslationProvider>(), dao)
        model.state.first { it.hasMore && !it.loading }
        assertEquals(50, model.state.value.history.size)
        model.state.first { it.credentialAliases.isNotEmpty() }
        assertEquals(listOf("provider"), model.state.value.providers)
        assertEquals(listOf("model"), model.state.value.models)
        assertEquals(listOf("Office"), model.state.value.credentialAliases)
        assertTrue(model.state.value.hasMore)
        assertEquals(55, dao.page(title = "translated", limit = 60, offset = 0).size)
        model.loadMore()
        model.state.first { !it.loading && !it.hasMore }
        assertEquals(55, model.state.value.history.size)
        assertFalse(model.state.value.hasMore)
        model.setFilter(TranslationHistoryFilter(title = "Title 4", model = "model", credentialAlias = "Office", afterMillis = 40, beforeMillis = 49))
        model.state.first { it.history.size == 10 }
        assertEquals(10, model.state.value.history.size)
        model.delete("49")
        model.state.first { it.history.size == 9 }
        assertEquals(9, model.state.value.history.size)
        model.clearHistory()
        model.state.first { it.history.isEmpty() }
        assertTrue(model.state.value.history.isEmpty())
        model.setFilter(TranslationHistoryFilter())
        model.state.first { it.filter == TranslationHistoryFilter() && !it.loading }
        assertTrue(model.state.value.history.isEmpty())
        graph.stop()
        graph.db.close()
    }

    @Test fun aUsedUpBudgetIsNotAFailedConnection() = runTest {
        val graph = testGraph()
        graph.prefs.set(AiDailyLimitPref, "0")
        val model = TranslationSettingsViewModel(graph.get<TranslationProvider>(), graph.db.translationHistory())
        model.testConnection()
        model.state.first { !it.testing }
        assertEquals(TranslationConnectionStatus.LimitReached, model.state.value.connection)
        graph.stop()
        graph.db.close()
    }

    @Test fun invalidConfigurationReportsAnErrorWithoutChangingProvider() = runTest {
        val graph = testGraph()
        val model = TranslationSettingsViewModel(graph.get<TranslationProvider>(), graph.db.translationHistory())
        model.configure(TranslationEndpoint("http://example.org", "model"), null, null)
        model.state.first { it.error != null }
        assertNotNull(model.state.value.error)
        assertNull(model.state.value.configuration)
        model.dismissError()
        assertNull(model.state.value.error)
        graph.stop()
        graph.db.close()
    }

    private fun entry(index: Int) = TranslationHistory(
        id = index.toString(), source = "source", workId = "work", workKind = "book", field = "title",
        titleReference = "Title $index", sourceText = "Original", sourceLanguage = "fr", targetLanguage = "en",
        createdAtMillis = index.toLong(), provider = "provider", model = "model", credentialAlias = "Office",
        credentialVersion = "version", result = "Translated",
    )
}
