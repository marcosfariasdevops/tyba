package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranslationProvidersTest {
    private val home = ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1")
    private val cloud = ProviderDraft(name = "Router", baseUrl = "https://example.org/v1", model = "m1", external = true, key = KeyDraft("Reading", "first-key"))

    @Test fun aSavedProviderIsInUseAndItsKeyCountsUp() = runTest {
        val graph = testGraph(secretVault = FakeSecretVault())
        val providers = graph.get<TranslationProviders>()
        assertEquals(emptyList(), providers.saved.first())
        val id = assertIs<ProviderSave.Saved>(providers.save(home)).id
        val local = providers.saved.first().single()
        assertEquals(SavedProvider(id, "Home", home.baseUrl, "m1", inUse = true), local)
        assertTrue(local.ready)
        assertIs<ProviderSave.Saved>(providers.save(cloud))
        assertEquals(ProviderKey("Reading", 1), providers.saved.first().single().key)
        assertIs<ProviderSave.Saved>(providers.replaceKey(id, "second-key"))
        val service = providers.saved.first().single()
        assertEquals(ProviderKey("Reading", 2), service.key)
        assertTrue(service.ready)
        assertFalse(service.toString().contains("second-key"))
        assertNull(providers.keyStoreProblem())
        providers.delete(id)
        assertEquals(emptyList(), providers.saved.first())
        graph.stop()
        graph.db.close()
    }

    @Test fun aRefusedDraftSaysWhyAndChangesNothing() = runTest {
        val graph = testGraph()
        val providers = graph.get<TranslationProviders>()
        assertEquals(ProviderSave.Refused(DraftProblem.ADDRESS_INVALID), providers.save(home.copy(baseUrl = "http://example.org")))
        assertEquals(ProviderSave.Refused(DraftProblem.KEY_NEEDED), providers.save(cloud.copy(key = KeyDraft("Reading"))))
        assertEquals(ProviderSave.Refused(DraftProblem.KEY_NOT_STORED), providers.save(cloud))
        assertEquals(ProviderSave.Refused(DraftProblem.GONE), providers.replaceKey("gone", "key"))
        assertNotNull(providers.keyStoreProblem())
        assertEquals(emptyList(), providers.saved.first())
        graph.stop()
        graph.db.close()
    }

    @Test fun aTestOverTheDailyLimitIsNotAFailure() = runTest {
        val graph = testGraph()
        graph.prefs.set(AiDailyLimitPref, "0")
        assertEquals(listOf(ProviderTest.AskingModel("m1"), ProviderTest.LimitReached), graph.get<TranslationProviders>().test(home).toList())
        graph.stop()
        graph.db.close()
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
        val providers = FakeTranslationProviders()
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

    @Test fun aTypedKeyIsNotInTheTextOfItsDraft() {
        assertFalse(cloud.toString().contains("first-key"))
    }

    @Test fun theHostIsReadFromAnAddressOfEitherScheme() {
        assertEquals("openrouter.ai", providerHost("https://openrouter.ai/api/v1"))
        assertEquals("192.168.0.20", providerHost("http://192.168.0.20:11434/v1"))
        assertNull(providerHost("ftp://openrouter.ai"))
        assertNull(providerHost("openrouter.ai"))
    }
}
