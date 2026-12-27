package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DraftProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.KeyDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationProviderViewModelTest {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    @Test fun savingAndTestingReachTheProviderOnlyWhenAsked() = runTest {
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
        val model = TranslationProviderViewModel(graph.get<TranslationProviders>())
        val draft = ProviderDraft(name = "Router", baseUrl = "https://example.org/v1", model = "model", external = true, key = KeyDraft("Office", "first-token"))
        model.save(draft)
        assertEquals(1, assertNotNull(model.state.first { it.inUse != null }.inUse?.key).version)
        model.save(draft.copy(key = KeyDraft("Office", "second-token")))
        model.state.first { it.inUse?.key?.version == 2 }
        assertFalse(model.state.value.toString().contains("second-token"))
        assertEquals(0, requests)
        model.test(assertNotNull(model.state.value.inUse).draft())
        assertIs<ProviderTest.Connected>(model.state.first { it.test != null && !it.testing }.test)
        assertEquals(1, requests)
        model.delete(assertNotNull(model.state.value.inUse).id)
        model.state.first { it.saved.isEmpty() }
        assertNull(model.state.value.test)
        assertEquals(1, requests)
        graph.stop()
        graph.db.close()
        http.close()
    }

    @Test fun aRefusedSaveSaysWhyUntilItIsDismissed() = runTest {
        val providers = FakeTranslationProviders()
        val model = TranslationProviderViewModel(providers)
        model.save(ProviderDraft(name = "Home", baseUrl = "home", model = "m1"))
        assertEquals(DraftProblem.ADDRESS_INVALID, model.state.value.refused)
        assertEquals(emptyList(), providers.saved.value)
        model.dismissProblem()
        assertNull(model.state.value.refused)
    }

    @Test fun aTestCanBeStopped() = runTest {
        val providers = FakeTranslationProviders()
        providers.testing = { _, emit ->
            emit(ProviderTest.AskingModels)
            awaitCancellation()
        }
        val model = TranslationProviderViewModel(providers)
        model.test(ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1/v1"))
        assertTrue(model.state.value.testing)
        model.stopTest()
        assertFalse(model.state.value.testing)
        assertNull(model.state.value.test)
    }
}
