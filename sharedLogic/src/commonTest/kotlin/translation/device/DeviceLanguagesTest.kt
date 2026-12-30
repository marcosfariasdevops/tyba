package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiMeteredPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderSave
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.Buffer
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MB = 1_000_000L

class DeviceLanguagesTest {
    private val models = FakeDeviceModels()
    private val translator = FakeDeviceTranslator()
    private val home = ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1")
    private val english = ModelPair("en", "pt")
    private val japanese = ModelPair("ja", "pt")

    private suspend fun TestScope.graph(): TestGraph = testGraph(dispatcher = UnconfinedTestDispatcher(testScheduler)).also {
        it.koin.loadModules(
            listOf(
                module {
                    single<DeviceModels> { models }
                    single<DeviceTranslator> { translator }
                },
            ),
        )
        it.prefs.set(OtherLanguagesPref, "pt-BR")
    }

    private val TestGraph.languages: DeviceLanguages get() = get()
    private val TestGraph.providers: TranslationProviders get() = get()

    private suspend fun TestGraph.device(): SavedProvider? = providers.saved.first().firstOrNull { it.device != null }

    private suspend fun TestGraph.language(code: String, target: String? = null): DeviceLanguage = languages.state(target).first().languages.single { it.code == code }

    private suspend fun TestGraph.end() {
        stop()
        db.close()
    }

    @Test fun itIsAProviderFromItsFirstDownloadUntilTheLastFileIsGone() = runTest {
        val graph = graph()
        assertNull(graph.device())
        graph.languages.download("en", "pt-BR")
        assertEquals(SavedProvider(DEVICE_PROVIDER, "This device", "", "TinyTranslate", translates = setOf(TranslatedField.TITLE, TranslatedField.DESCRIPTION), device = OnDevice("pt-BR", DeviceFiles.COMING)), graph.device())
        models.arrive(english)
        assertEquals(OnDevice("pt-BR", DeviceFiles.READY), graph.device()?.device)
        assertTrue(graph.device()?.ready == true)
        graph.prefs.set(OtherLanguagesPref, "fr")
        assertEquals(OnDevice("fr", DeviceFiles.MISSING), graph.device()?.device)
        graph.prefs.set(OtherLanguagesPref, "pt-BR")
        graph.languages.remove("en", "pt-BR")
        assertEquals(emptyMap(), models.installed.value)
        assertNull(graph.device())
        graph.end()
    }

    @Test fun aDownloadPutsItInUseOnlyWhereNoProviderIs() = runTest {
        val graph = graph()
        graph.providers.save(home)
        graph.languages.download("en", "pt-BR")
        assertEquals(listOf("This device" to false, "Home" to true), graph.providers.saved.first().map { it.name to it.inUse })
        graph.providers.choose(DEVICE_PROVIDER)
        assertEquals(listOf(true, false), graph.providers.saved.first().map { it.inUse })
        graph.end()
    }

    @Test fun aDownloadDoesNotTakeAKindOfTextThatNobodyTranslatesAnyMore() = runTest {
        val graph = graph()
        graph.providers.save(home)
        val second = graph.providers.save(home.copy(name = "Second"))
        graph.providers.choose((second as ProviderSave.Saved).id, listOf(TranslatedField.DESCRIPTION))
        graph.providers.delete(second.id)
        graph.languages.download("en", "pt-BR")
        assertEquals(mapOf("This device" to emptySet(), "Home" to setOf(TranslatedField.TITLE)), graph.providers.saved.first().associate { it.name to it.translates })
        graph.end()
    }

    @Test fun aServerSavedAfterItDoesNotTakeItsPlace() = runTest {
        val graph = graph()
        graph.languages.download("en", "pt-BR")
        graph.providers.save(home)
        assertEquals(listOf("This device" to true, "Home" to false), graph.providers.saved.first().map { it.name to it.inUse })
        // without files it is no provider, so the next server is the one in use
        graph.languages.cancel("en", "pt-BR")
        graph.providers.delete(graph.providers.saved.first().single().id)
        graph.providers.save(home)
        assertEquals(listOf("Home" to true), graph.providers.saved.first().map { it.name to it.inUse })
        graph.end()
    }

    @Test fun whoComesAfterTheOnlyProviderGetsNeitherCommentsNorSubtitles() = runTest {
        val first = setOf(TranslatedField.TITLE, TranslatedField.DESCRIPTION)
        val graph = graph()
        graph.languages.download("en", "pt-BR")
        graph.providers.choose(DEVICE_PROVIDER, automatic = true)
        graph.languages.cancel("en", "pt-BR")
        val server = assertIs<ProviderSave.Saved>(graph.providers.save(home)).id
        assertEquals(mapOf("Home" to first), graph.providers.saved.first().associate { it.name to it.translates })
        graph.providers.choose(server, automatic = true)
        graph.providers.delete(server)
        graph.languages.download("en", "pt-BR")
        assertEquals(mapOf("This device" to first), graph.providers.saved.first().associate { it.name to it.translates })
        graph.end()
    }

    @Test fun whereTheProgramDoesNotRunItIsNoProvider() = runTest {
        translator.available = false
        val graph = graph()
        models.arrive(english)
        assertFalse(graph.languages.available.first())
        assertNull(graph.device())
        graph.end()
    }

    @Test fun aLanguageSaysWhatItLacksAndWhatItTakes() = runTest {
        val graph = graph()
        assertEquals(DeviceLanguage("en", missingBytes = 52 * MB, bytes = 0, ownBytes = 10 * MB), graph.language("en"))
        assertEquals("no", graph.languages.state().first()["nb-NO"]?.code)
        assertNull(graph.languages.state().first()["pt-PT"])
        models.arrive(english)
        assertEquals(DeviceLanguage("en", missingBytes = 0, bytes = 10 * MB, ownBytes = 10 * MB), graph.language("en"))
        assertEquals(DeviceLanguage("ja", missingBytes = 10 * MB, bytes = 0, ownBytes = 10 * MB), graph.language("ja"))
        assertEquals(42 * MB, graph.languages.state().first().sharedBytes)
        graph.languages.download("ja", "pt-BR")
        models.progress(japanese, 4 * MB)
        assertEquals(ModelDownload.Running(4 * MB, 10 * MB), graph.language("ja").download)
        // no model writes this one
        assertEquals(DeviceLanguagesState("ko", emptyList()), graph.languages.state("ko").first().copy(unusedBytes = 0, sharedBytes = 0))
        graph.end()
    }

    @Test fun removingALanguageKeepsWhatTheOthersNeed() = runTest {
        val graph = graph()
        models.arrive(english)
        models.arrive(japanese)
        graph.languages.remove("en", "pt-BR")
        assertTrue(graph.language("ja").ready)
        assertEquals(42 * MB, graph.languages.state().first().sharedBytes)
        assertEquals(10 * MB, graph.language("en").missingBytes)
        graph.languages.remove("ja", "pt-BR")
        assertEquals(emptyMap(), models.installed.value)
        graph.end()
    }

    @Test fun whatNoLanguageUsesCanBeRemoved() = runTest {
        val graph = graph()
        models.arrive(english)
        models.arrive(ModelPair("ja", "fr"))
        // Japanese is ready for Portuguese too, and French is not
        assertEquals(10 * MB, graph.languages.state().first().unusedBytes)
        graph.languages.removeUnused("pt-BR")
        assertEquals(0, graph.languages.state().first().unusedBytes)
        assertTrue(graph.language("en").ready)
        // the target changed, and nothing that is here writes the new one
        assertEquals(62 * MB, graph.languages.state("de").first().unusedBytes)
        graph.languages.removeUnused("de")
        assertEquals(emptyMap(), models.installed.value)
        graph.end()
    }

    @Test fun onlyADownloadAsksAboutAMeteredConnection() = runTest {
        val graph = graph()
        graph.device.metered.value = true
        assertTrue(graph.languages.state().first().metered)
        graph.languages.download("en", "pt-BR")
        assertEquals(emptyList(), models.overMetered)
        models.fail(english, ModelProblem.METERED)
        assertEquals(ModelDownload.Failed(ModelProblem.METERED), graph.language("en").download)
        graph.languages.download("en", "pt-BR", overMetered = true)
        assertEquals(listOf(english), models.overMetered)
        // the person lets translation use such a connection as any other
        graph.prefs.set(AiMeteredPref, "auto")
        assertFalse(graph.languages.state().first().metered)
        graph.languages.download("ja", "pt-BR")
        assertEquals(listOf(english, japanese), models.overMetered)
        graph.end()
    }

    @Test fun aPickedFileCountsLikeADownloadedOne() = runTest {
        val graph = graph()
        assertEquals(ModelImport.Failed(ModelProblem.MISMATCH), graph.languages.import(Buffer().writeUtf8("else")))
        assertNull(graph.device())
        models.files(english).forEach { assertIs<ModelImport.Done>(graph.languages.import(Buffer().writeUtf8(it.name))) }
        assertTrue(graph.language("en").ready)
        assertTrue(graph.device()?.inUse == true)
        graph.end()
    }
}
