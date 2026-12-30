package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DraftProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.KeyDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderHealth
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationProviderViewModelTest {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private val home = SavedProvider("home", "Home server", "http://192.168.0.20:11434/v1", "qwen3", translates = TranslatedField.entries.toSet())
    private val router = SavedProvider("router", "OpenRouter", "https://openrouter.ai/api/v1", "qwen/qwen3-8b", "Qwen3 8B", external = true, key = ProviderKey("Personal", 2), allowedAtMillis = 5)

    @Test fun savingSendsNothing() = runTest {
        var requests = 0
        val http = HttpClient(MockEngine) {
            followRedirects = false
            engine {
                dispatcher = UnconfinedTestDispatcher(testScheduler)
                addHandler {
                    requests++
                    respond("")
                }
            }
        }
        val graph = testGraph(http, secretVault = FakeSecretVault())
        val model = TranslationProviderViewModel(graph.get<TranslationProviders>())
        model.fill()
        model.allow(true)
        assertFalse(model.state.value.toString().contains("first-token"))
        model.save()
        val saved = model.state.first { it.saved.isNotEmpty() }.saved.single()
        assertEquals(1, assertNotNull(saved.key).version)
        assertEquals(0, requests)
        model.delete(saved.id)
        model.state.first { it.saved.isEmpty() }
        assertEquals(0, requests)
        graph.stop()
        graph.db.close()
        http.close()
    }

    private fun TranslationProviderViewModel.fill() {
        add(external = true)
        changeName(" Router ")
        changeAddress("https://example.org/v1")
        changeModel(ProviderModel("m1", "Model 1"))
        changeAlias("Office")
        changeKey("first-token")
    }

    @Test fun aRefusedSaveKeepsTheFormAndSaysWhyUntilItChanges() = runTest {
        val providers = FakeTranslationProviders()
        val model = TranslationProviderViewModel(providers)
        model.add(external = false)
        assertFalse(model.state.value.canSave)
        model.changeName("Home")
        model.changeAddress("home")
        model.changeModel(ProviderModel("m1"))
        assertTrue(model.state.value.canSave)
        model.save()
        assertEquals(DraftProblem.ADDRESS_INVALID, model.state.value.problem)
        assertEquals(emptyList(), providers.saved.value)
        model.changeAddress("http://127.0.0.1/v1")
        assertNull(model.state.value.problem)
        model.save()
        assertNull(model.state.value.form)
        assertEquals("Home", providers.saved.value.single().name)
    }

    @Test fun aNewOutsideServiceIsSavedWithTheAnswerThePersonGave() = runTest {
        val providers = FakeTranslationProviders(clock = { 7 })
        val model = TranslationProviderViewModel(providers)
        model.fill()
        model.save()
        assertNull(providers.saved.value.single().allowedAtMillis)
        model.fill()
        model.allow(true)
        model.save()
        val second = providers.saved.value.last()
        assertEquals("Router", second.name)
        assertEquals("Model 1", second.modelName)
        assertEquals(7, second.allowedAtMillis)
    }

    @Test fun anotherHostAsksForThePermissionAndTheKeyAgain() = runTest {
        val providers = FakeTranslationProviders(listOf(router))
        val model = TranslationProviderViewModel(providers)
        model.edit("router")
        assertTrue(assertNotNull(model.state.value.form).run { allowed && keepsKey && filled })
        model.changeAddress("https://other.example/v1")
        assertFalse(assertNotNull(model.state.value.form).run { allowed || keepsKey || filled })
        model.changeAddress(router.baseUrl)
        assertTrue(assertNotNull(model.state.value.form).run { allowed && keepsKey })
        model.changeKey("typed")
        assertFalse(assertNotNull(model.state.value.form).keepsKey)
        model.changeKey("")
        assertTrue(assertNotNull(model.state.value.form).keepsKey)
    }

    @Test fun thePermissionOfASavedProviderChangesAtOnceAndKeepsItsDayOtherwise() = runTest {
        val providers = FakeTranslationProviders(listOf(router), clock = { 9 })
        val model = TranslationProviderViewModel(providers)
        model.edit("router")
        model.changeName("Router")
        model.save()
        assertEquals(5, providers.saved.value.single().allowedAtMillis)
        model.edit("router")
        model.allow(false)
        assertNull(providers.saved.value.single().allowedAtMillis)
        model.allow(true)
        assertEquals(9, providers.saved.value.single().allowedAtMillis)
    }

    @Test fun aPermissionTakenBackElsewhereIsNotGivenAgainByAnOpenForm() = runTest {
        val providers = FakeTranslationProviders(listOf(router))
        val model = TranslationProviderViewModel(providers)
        model.edit("router")
        model.changeName("Router")
        providers.allow("router", false)
        assertFalse(assertNotNull(model.state.value.form).allowed)
        model.save()
        assertEquals("Router", providers.saved.value.single().name)
        assertNull(providers.saved.value.single().allowedAtMillis)
    }

    @Test fun anotherPortAsksForTheKeyAgainAndKeepsThePermission() = runTest {
        val model = TranslationProviderViewModel(FakeTranslationProviders(listOf(router)))
        model.edit("router")
        model.changeAddress("https://openrouter.ai:8443/api/v1")
        assertTrue(assertNotNull(model.state.value.form).allowed)
        assertFalse(assertNotNull(model.state.value.form).run { keepsKey || filled })
        model.changeKey("typed")
        assertTrue(assertNotNull(model.state.value.form).filled)
    }

    @Test fun aTestTakesTheFormAsItIsAndKeepsTheModelsItListed() = runTest {
        val providers = FakeTranslationProviders()
        val model = TranslationProviderViewModel(providers)
        model.add(external = false)
        model.changeAddress(" http://127.0.0.1/v1 ")
        model.test()
        assertEquals("http://127.0.0.1/v1", providers.tested.single().baseUrl)
        assertEquals(listOf(ProviderModel("m1", "Model 1")), model.state.value.form?.models)
        model.changeModel(ProviderModel("m1", "Model 1"))
        assertNull(model.state.value.test)
        assertEquals(1, model.state.value.form?.models?.size)
        model.changeAddress("http://127.0.0.2/v1")
        assertEquals(0, model.state.value.form?.models?.size)
    }

    @Test fun aTestCanBeStopped() = runTest {
        val providers = FakeTranslationProviders(listOf(home))
        providers.testing = { _, emit ->
            emit(ProviderTest.AskingModels)
            awaitCancellation()
        }
        val model = TranslationProviderViewModel(providers)
        model.edit("home")
        model.test()
        assertTrue(model.state.value.testing)
        assertFalse(model.state.value.canSave)
        model.stopTest()
        assertFalse(model.state.value.testing)
        assertNull(model.state.value.test)
        assertTrue(model.state.value.canSave)
    }

    @Test fun aRejectedKeyIsNotSavedUntilItChanges() = runTest {
        val providers = FakeTranslationProviders()
        providers.testing = { _, emit -> emit(ProviderTest.Failed(ProviderProblem.KEY_REJECTED)) }
        val model = TranslationProviderViewModel(providers)
        model.fill()
        model.test()
        assertFalse(model.state.value.canSave)
        model.changeKey("second-token")
        assertTrue(model.state.value.canSave)
    }

    @Test fun aSavedKeyIsReplacedByItsNextVersionAndRemovedWithItsNameKept() = runTest {
        val providers = FakeTranslationProviders(listOf(router))
        val model = TranslationProviderViewModel(providers)
        model.edit("router")
        model.openReplace()
        model.replaceKey(" ")
        assertEquals(DraftProblem.KEY_INVALID, model.state.value.refused)
        assertTrue(model.state.value.replacing)
        model.replaceKey("next-token")
        assertFalse(model.state.value.replacing)
        assertEquals(3, model.state.value.form?.saved?.key?.version)
        model.removeKey()
        assertEquals(ProviderKey("Personal", 3, saved = false), providers.saved.value.single().key)
        val form = assertNotNull(model.state.value.form)
        assertEquals(KeyDraft("Personal"), form.sent().key)
        assertFalse(form.keepsKey || form.filled || model.state.value.replacing)
    }

    @Test fun aProviderWhoseKeyWasRemovedIsSavedWithAnotherOrAsOneThatAsksForNone() = runTest {
        val removed = router.copy(key = ProviderKey("Personal", 2, saved = false))
        val providers = FakeTranslationProviders(listOf(removed, removed.copy(id = "other")))
        val model = TranslationProviderViewModel(providers)
        model.edit("router")
        assertFalse(model.state.value.canSave)
        model.changeKey("typed")
        model.changeKey("")
        assertEquals(KeyDraft("Personal"), model.state.value.form?.sent()?.key)
        model.changeKey("typed")
        model.save()
        assertEquals(ProviderKey("Personal", 3), providers.saved.value.first().key)
        model.edit("other")
        model.changeAlias("")
        assertTrue(model.state.value.canSave)
        model.save()
        assertNull(providers.saved.value.last().key)
        assertTrue(providers.saved.value.last().ready)
    }

    @Test fun aModelListedTwiceShowsOnce() = runTest {
        val providers = FakeTranslationProviders(listOf(home))
        providers.testing = { _, emit -> emit(ProviderTest.Connected(listOf(ProviderModel("m1", "One"), ProviderModel("m2"), ProviderModel("m1", "Again")), "m1", 1)) }
        val model = TranslationProviderViewModel(providers)
        model.edit("home")
        model.test()
        assertEquals(listOf(ProviderModel("m1", "One"), ProviderModel("m2")), model.state.value.form?.models)
    }

    @Test fun spacesAroundAnAddressDoNotHideItsHost() = runTest {
        val model = TranslationProviderViewModel(FakeTranslationProviders(listOf(router)))
        model.edit("router")
        model.changeAddress(" ${router.baseUrl} ")
        assertTrue(assertNotNull(model.state.value.form).run { allowed && keepsKey })
    }

    @Test fun theSecureStoreIsAskedAgain() = runTest {
        val providers = FakeTranslationProviders()
        providers.storeProblem = SecretFailure.LOCKED
        val model = TranslationProviderViewModel(providers)
        model.add(external = true)
        assertEquals(SecretFailure.LOCKED, model.state.value.store)
        providers.storeProblem = null
        model.checkStore()
        assertNull(model.state.value.store)
    }

    @Test fun aProviderThatFailsIsAskedAgainAndNoOtherTakesItsPlace() = runTest {
        val silent = home.copy(health = ProviderHealth(ProviderProblem.UNREACHABLE, 3))
        val providers = FakeTranslationProviders(listOf(silent, router))
        val model = TranslationProviderViewModel(providers)
        assertEquals(listOf(silent), model.state.value.failing)
        model.retry("home")
        assertEquals(listOf("home"), providers.retried)
        assertNull(model.state.value.retrying)
        assertEquals(emptyList(), model.state.value.failing)
        model.edit("home")
        model.delete("home")
        assertNull(model.state.value.form)
        assertEquals(listOf(router), model.state.value.saved)
        // one that translates nothing fails nobody
        providers.saved.value = listOf(router.copy(health = ProviderHealth(ProviderProblem.UNREACHABLE, 3)))
        assertEquals(emptyList(), model.state.value.failing)
    }
}
