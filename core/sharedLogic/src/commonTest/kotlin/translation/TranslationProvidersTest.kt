package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranslationProvidersTest {
    private val home = ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1")
    private val cloud = ProviderDraft(name = "Router", baseUrl = "https://example.org/v1", model = "m1", external = true, key = KeyDraft("Reading", "first-key"))

    private val TestGraph.providers: TranslationProviders get() = get()

    private suspend fun TestGraph.save(draft: ProviderDraft): String = assertIs<ProviderSave.Saved>(providers.save(draft)).id

    private suspend fun TestGraph.provider(id: String): SavedProvider = providers.saved.first().single { it.id == id }

    private suspend fun TestGraph.key(id: String): String = prefs.prefValue(translationKeyPref(id))

    private suspend fun TestGraph.end() {
        stop()
        db.close()
    }

    /** A provider with [models] that answers with [chat]; each request is noted in [seen] with its key. */
    private class Service(test: TestScope, var models: String? = """{"object":"list","data":[{"id":"m1"},{"id":"q/m2","name":"Model 2"},{"id":""}]}""", var chat: HttpStatusCode = HttpStatusCode.OK) {
        val seen = mutableListOf<String>()
        val http = HttpClient(MockEngine) {
            followRedirects = false
            engine {
                dispatcher = UnconfinedTestDispatcher(test.testScheduler)
                addHandler { request ->
                    seen += request.url.encodedPath + " " + request.headers[HttpHeaders.Authorization]
                    if (request.url.encodedPath.endsWith("/models")) models?.let { respond(it) } ?: respond("", HttpStatusCode.NotFound) else respond("""{"choices":[{"message":{"content":"Bonjour"}}]}""", chat)
                }
            }
        }
    }

    @Test fun aServerWithoutAKeyIsSavedOnADeviceWithoutASecretStore() = runTest {
        val graph = testGraph()
        assertEquals(emptyList(), graph.providers.saved.first())
        val id = graph.save(home.copy(name = " Home ", baseUrl = home.baseUrl + " "))
        val saved = graph.provider(id)
        assertEquals(SavedProvider(id, "Home", home.baseUrl, "m1", translates = setOf(TranslatedField.TITLE, TranslatedField.DESCRIPTION), assists = true), saved)
        assertTrue(saved.ready)
        assertEquals(SecretFailure.STORE_FAILED, graph.providers.keyStoreProblem())
        assertEquals(ProviderSave.Refused(DraftProblem.KEY_NOT_STORED), graph.providers.save(cloud))
        assertEquals(listOf(id), graph.providers.saved.first().map { it.id })
        graph.end()
    }

    @Test fun oneOfSeveralIsInUseAndADeletedOneLeavesNone() = runTest {
        val graph = testGraph(secretVault = FakeSecretVault())
        val first = graph.save(home)
        val second = graph.save(cloud)
        val third = graph.save(home)
        assertEquals(3, setOf(first, second, third).size)
        assertEquals(listOf(first to true, second to false, third to false), graph.providers.saved.first().map { it.id to it.inUse })
        graph.providers.choose("gone")
        assertTrue(graph.provider(first).inUse)
        graph.providers.choose(second)
        assertEquals(listOf(second), graph.providers.saved.first().filter { it.inUse }.map { it.id })
        graph.providers.delete(second)
        assertEquals(listOf(first to false, third to false), graph.providers.saved.first().map { it.id to it.inUse })
        assertEquals("", graph.key(second))
        listOf(first, third).forEach { graph.providers.delete(it) }
        assertTrue(graph.provider(graph.save(home)).inUse)
        graph.end()
    }

    @Test fun theVersionOfAKeyNeverGoesBack() = runTest {
        val graph = testGraph(secretVault = FakeSecretVault())
        val id = graph.save(cloud)
        assertEquals(ProviderKey("Reading", 1), graph.provider(id).key)
        assertEquals("first-key", graph.key(id))
        graph.save(graph.provider(id).draft().copy(key = KeyDraft("Evening")))
        assertEquals(ProviderKey("Evening", 1), graph.provider(id).key)
        assertEquals(ProviderSave.Saved(id), graph.providers.replaceKey(id, " second-key\n"))
        assertEquals("second-key", graph.key(id))
        graph.providers.removeKey(id)
        assertEquals(ProviderKey("Evening", 2, saved = false), graph.provider(id).key)
        assertEquals("", graph.key(id))
        assertEquals(ProviderSave.Refused(DraftProblem.KEY_NEEDED), graph.providers.save(cloud.copy(id = id, key = KeyDraft("Evening"))))
        graph.providers.replaceKey(id, "third-key")
        assertEquals(ProviderKey("Evening", 3), graph.provider(id).key)
        graph.save(graph.provider(id).draft().copy(key = null))
        assertNull(graph.provider(id).key)
        assertEquals("", graph.key(id))
        val rows = graph.db.settings().list().filter { it.key.startsWith("device.translation.") }
        assertFalse(rows.any { "-key" in it.value }, rows.toString())
        graph.end()
    }

    @Test fun aKeyStaysWithItsServerAndConsentWithItsHost() = runTest {
        val graph = testGraph(secretVault = FakeSecretVault(), clock = { 7 })
        val id = graph.save(cloud)
        assertNull(graph.provider(id).allowedAtMillis)
        assertFalse(graph.provider(id).ready)
        graph.providers.allow(id, true)
        assertEquals(7, graph.provider(id).allowedAtMillis)
        val draft = graph.provider(id).draft()
        for (url in listOf("https://example.net/v1", "https://example.org:8443/v1")) assertEquals(ProviderSave.Refused(DraftProblem.KEY_NEEDED), graph.providers.save(draft.copy(baseUrl = url)))
        assertEquals("https://example.org/v1", graph.provider(id).baseUrl)
        graph.save(draft.copy(baseUrl = "https://example.org:443/v2", model = "m2"))
        assertTrue(graph.provider(id).ready)
        graph.save(draft.copy(baseUrl = "https://example.net/v1", key = KeyDraft("Reading", "other-key")))
        assertNull(graph.provider(id).allowedAtMillis)
        graph.providers.allow(id, true)
        graph.providers.allow(id, false)
        assertNull(graph.provider(id).allowedAtMillis)
        val local = graph.save(home)
        graph.providers.allow(local, true)
        assertNull(graph.provider(local).allowedAtMillis)
        graph.end()
    }

    @Test fun aRefusedDraftSaysWhyAndChangesNothing() = runTest {
        val graph = testGraph(secretVault = FakeSecretVault())
        val refused = listOf(
            home.copy(name = " ") to DraftProblem.NAME_MISSING,
            home.copy(baseUrl = "127.0.0.1/v1") to DraftProblem.ADDRESS_INVALID,
            cloud.copy(baseUrl = "https://key@example.org") to DraftProblem.ADDRESS_INVALID,
            cloud.copy(baseUrl = "https://example.org?key=x") to DraftProblem.ADDRESS_INVALID,
            home.copy(baseUrl = "http://example.org/v1") to DraftProblem.ADDRESS_NOT_LOCAL,
            home.copy(baseUrl = "https://example.org/v1") to DraftProblem.ADDRESS_NOT_LOCAL,
            cloud.copy(baseUrl = "http://example.org/v1", key = null) to DraftProblem.ADDRESS_NOT_SECURE,
            home.copy(key = cloud.key) to DraftProblem.ADDRESS_NOT_SECURE,
            home.copy(model = " ") to DraftProblem.MODEL_MISSING,
            cloud.copy(key = KeyDraft(" ", "first-key")) to DraftProblem.KEY_NAME_MISSING,
            cloud.copy(key = KeyDraft("Reading", " ")) to DraftProblem.KEY_INVALID,
            cloud.copy(key = KeyDraft("same", "same")) to DraftProblem.KEY_INVALID,
            cloud.copy(key = KeyDraft("Reading", "two words")) to DraftProblem.KEY_INVALID,
            cloud.copy(key = KeyDraft("Reading")) to DraftProblem.KEY_NEEDED,
            home.copy(id = "gone") to DraftProblem.GONE,
        )
        for ((draft, problem) in refused) assertEquals(ProviderSave.Refused(problem), graph.providers.save(draft), draft.toString())
        assertEquals(ProviderSave.Refused(DraftProblem.GONE), graph.providers.replaceKey("gone", "key"))
        assertEquals(emptyList(), graph.providers.saved.first())
        assertEquals(ProviderSave.Refused(DraftProblem.KEY_NAME_MISSING), graph.providers.replaceKey(graph.save(cloud.copy(key = null)), "key"))
        graph.end()
    }

    @Test fun aStoreThatRefusesTheKeyLeavesTheProviderAsItWas() = runTest {
        val vault = FakeSecretVault()
        val graph = testGraph(secretVault = vault)
        val id = graph.save(cloud)
        vault.available = false
        vault.failure = SecretFailure.LOCKED
        assertEquals(SecretFailure.LOCKED, graph.providers.keyStoreProblem())
        assertEquals(ProviderSave.Refused(DraftProblem.KEY_NOT_STORED), graph.providers.save(cloud.copy(id = id, baseUrl = "https://example.net/v1")))
        assertEquals(ProviderSave.Refused(DraftProblem.KEY_NOT_STORED), graph.providers.replaceKey(id, "second-key"))
        assertEquals(ProviderTest.Invalid(DraftProblem.KEY_NOT_STORED), graph.providers.test(graph.provider(id).draft()).last())
        vault.available = true
        assertNull(graph.providers.keyStoreProblem())
        assertEquals("https://example.org/v1" to 1, graph.provider(id).let { it.baseUrl to it.key?.version })
        assertEquals("first-key", graph.key(id))
        // a key that was never opened since, or the settings still hold it
        val lost = graph.save(cloud)
        vault.loseKey()
        assertEquals(ProviderTest.Invalid(DraftProblem.KEY_NEEDED), graph.providers.test(cloud.copy(id = lost, key = KeyDraft("Reading"))).last())
        graph.end()
    }

    @Test fun aTestAsksForTheModelsAndThenForASentence() = runTest {
        val service = Service(this)
        val graph = testGraph(service.http)
        val models = listOf(ProviderModel("m1"), ProviderModel("q/m2", "Model 2"))
        val steps = graph.providers.test(cloud.copy(name = "")).toList()
        assertEquals(listOf(ProviderTest.AskingModels, ProviderTest.AskingModel("m1")), steps.dropLast(1))
        assertEquals(models to "m1", assertIs<ProviderTest.Connected>(steps.last()).let { it.models to it.model })
        // the key is tested without being saved, and the list alone counts for nothing
        assertEquals(listOf("/v1/models Bearer first-key", "/v1/chat/completions Bearer first-key"), service.seen)
        assertEquals(emptyList(), graph.providers.saved.first())
        val listed = assertIs<ProviderTest.Connected>(graph.providers.test(home.copy(model = "")).last())
        assertEquals(models to null, listed.models to listed.model)
        assertEquals(1, translationCount(graph.prefs.prefValue(AiUsagePref)))
        service.models = """[{"id":"m3","display_name":"Model 3"}]"""
        assertEquals(listOf(ProviderModel("m3", "Model 3")), assertIs<ProviderTest.Connected>(graph.providers.test(home).last()).models)
        assertEquals(ProviderTest.Invalid(DraftProblem.ADDRESS_NOT_SECURE), graph.providers.test(home.copy(key = cloud.key)).toList().single())
        assertEquals(ProviderTest.Invalid(DraftProblem.GONE), graph.providers.test(home.copy(id = "gone")).toList().single())
        graph.end()
    }

    @Test fun aTestThatFailsKeepsTheModelsItFound() = runTest {
        val service = Service(this, chat = HttpStatusCode.Unauthorized)
        val graph = testGraph(service.http)
        val failed = assertIs<ProviderTest.Failed>(graph.providers.test(home).last())
        assertEquals(ProviderProblem.KEY_REJECTED to 2, failed.problem to failed.models.size)
        service.models = null
        service.chat = HttpStatusCode.OK
        assertEquals(emptyList(), assertIs<ProviderTest.Connected>(graph.providers.test(home).last()).models)
        assertEquals(ProviderTest.Failed(ProviderProblem.BAD_ANSWER), graph.providers.test(home.copy(model = "")).last())
        graph.prefs.set(AiDailyLimitPref, "0")
        assertEquals(listOf(ProviderTest.AskingModels, ProviderTest.AskingModel("m1"), ProviderTest.LimitReached), graph.providers.test(home).toList())
        graph.end()
    }

    @Test fun aTestIsTheHealthOnlyOfTheProviderAsItIsSaved() = runTest {
        val service = Service(this, chat = HttpStatusCode.Unauthorized)
        val graph = testGraph(service.http, secretVault = FakeSecretVault(), clock = { 9 })
        val id = graph.save(cloud)
        val saved = graph.provider(id).draft()
        graph.providers.test(saved.copy(key = KeyDraft("Reading", "second-key"))).last()
        graph.providers.test(saved.copy(key = null)).last()
        graph.providers.test(cloud.copy(baseUrl = "https://example.net/v1", id = id)).last()
        for (other in listOf(saved.copy(model = "m2"), saved.copy(model = ""), saved.copy(baseUrl = "https://example.org/v2"))) graph.providers.test(other).last()
        assertNull(graph.provider(id).health)
        graph.providers.test(saved).last()
        assertEquals("/v1/chat/completions Bearer first-key", service.seen.last())
        assertEquals(ProviderHealth(ProviderProblem.KEY_REJECTED, 9), graph.provider(id).health)
        // another key starts anew
        graph.providers.replaceKey(id, "second-key")
        assertNull(graph.provider(id).health)
        service.chat = HttpStatusCode.OK
        assertEquals(ProviderHealth(null, 9), graph.providers.retry(id))
        assertEquals(ProviderHealth(null, 9), graph.provider(id).health)
        graph.save(cloud.copy(id = id, baseUrl = "https://example.net/v1"))
        assertNull(graph.provider(id).health)
        assertNull(graph.providers.retry("gone"))
        graph.end()
    }

    @Test fun theTestsOfADraftCountUnderTheProviderItBecomes() = runTest {
        val graph = testGraph(Service(this).http)
        graph.providers.test(home.copy(name = "")).last()
        val usage = graph.get<TranslationUsage>()
        assertEquals("127.0.0.1", usage.lastDays().first().single().provider)
        val id = graph.save(home)
        assertEquals(listOf(id to "Home"), usage.lastDays().first().map { it.providerId to it.provider })
        graph.providers.test(graph.provider(id).draft()).last()
        assertEquals(2, usage.lastDays().first().single().requests)
        assertNotEquals(id, graph.save(home))
        graph.end()
    }

    @Test fun aProviderIsReadyWithPermissionAndItsKey() {
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m1", external = true, key = ProviderKey("Reading", 2))
        assertFalse(service.ready)
        val allowed = service.copy(allowedAtMillis = 1)
        assertTrue(allowed.ready)
        assertFalse(allowed.copy(key = ProviderKey("Reading", 2, saved = false)).ready)
        assertEquals(KeyDraft("Reading"), allowed.draft().key)
        // why: to change something else must not turn a removed key into one that is not asked for
        assertEquals(KeyDraft("Reading"), allowed.copy(key = ProviderKey("Reading", 2, saved = false)).draft().key)
        assertNull(allowed.copy(key = null).draft().key)
    }

    @Test fun aProviderThatHadAKeyCanBecomeOneThatAsksForNone() = runTest {
        val graph = testGraph(secretVault = FakeSecretVault())
        for (providers in listOf(graph.get<TranslationProviders>(), FakeTranslationProviders())) {
            val id = assertIs<ProviderSave.Saved>(providers.save(cloud)).id
            assertIs<ProviderSave.Saved>(providers.save(home.copy(id = id)))
            val keyless = providers.saved.first().single()
            assertNull(keyless.key)
            assertTrue(keyless.ready)
            // the keys it had still count
            assertIs<ProviderSave.Saved>(providers.save(cloud.copy(id = id)))
            assertEquals(ProviderKey("Reading", 2), providers.saved.first().single().key)
        }
        graph.stop()
        graph.db.close()
    }

    @Test fun aRemovedKeyIsAskedForAgainAndIsNotAProviderWithoutOne() = runTest {
        val graph = testGraph(secretVault = FakeSecretVault())
        for (providers in listOf(graph.providers, FakeTranslationProviders())) {
            val id = assertIs<ProviderSave.Saved>(providers.save(cloud)).id
            providers.allow(id, true)
            providers.removeKey(id)
            val removed = providers.saved.first().single()
            assertEquals(ProviderKey("Reading", 1, saved = false), removed.key)
            assertFalse(removed.ready)
            assertEquals(ProviderSave.Refused(DraftProblem.KEY_NEEDED), providers.save(removed.draft().copy(name = "Other")))
            assertIs<ProviderSave.Saved>(providers.save(removed.draft().copy(key = null)))
            assertTrue(providers.saved.first().single().ready)
            assertIs<ProviderSave.Saved>(providers.save(removed.draft().copy(key = KeyDraft("Reading", "second-key"))))
            assertEquals(ProviderKey("Reading", 2), providers.saved.first().single().key)
        }
        graph.end()
    }

    @Test fun aTypedKeyIsNotInTheTextOfItsDraft() {
        assertFalse(cloud.toString().contains("first-key"))
        assertFalse(assertNotNull(cloud.trimmed().key).toString().contains("first-key"))
    }

    @Test fun theHostIsReadFromAnAddressOfEitherScheme() {
        assertEquals("openrouter.ai", providerHost("https://openrouter.ai/api/v1"))
        assertEquals("192.168.0.20", providerHost("http://192.168.0.20:11434/v1"))
        assertNull(providerHost("ftp://openrouter.ai"))
        assertNull(providerHost("openrouter.ai"))
    }
}
