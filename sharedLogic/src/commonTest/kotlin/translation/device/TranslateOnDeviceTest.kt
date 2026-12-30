package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiAnswer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiAssistant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDescriptionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiTitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiUsagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.DeviceNeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldTranslation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.MetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.Retranslation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationHistories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class TranslateOnDeviceTest {
    private val models = FakeDeviceModels()
    private val translator = FakeDeviceTranslator()
    private val english = ModelPair("en", "pt")
    private var requests = 0
    private var now = 1_000L

    /** A graph where this device translates and [pairs] are here. */
    private suspend fun TestScope.graph(vararg pairs: ModelPair = arrayOf(english)): TestGraph {
        val http = HttpClient(MockEngine) {
            engine {
                dispatcher = UnconfinedTestDispatcher(testScheduler)
                addHandler {
                    requests++
                    respond("""{"model":"m1","choices":[{"message":{"content":"from the server"}}]}""")
                }
            }
        }
        val graph = testGraph(http, dispatcher = UnconfinedTestDispatcher(testScheduler), clock = { now })
        graph.koin.loadModules(
            listOf(
                module {
                    single<DeviceModels> { models }
                    single<DeviceTranslator> { translator }
                },
            ),
        )
        graph.prefs.set(AiEnabledPref, true)
        graph.prefs.set(KeptLanguagesPref, "pt")
        graph.prefs.set(OtherLanguagesPref, "pt-BR")
        pairs.forEach(models::arrive)
        graph.get<TranslationProviders>().choose(DEVICE_PROVIDER)
        return graph
    }

    private val TestGraph.fields: MetadataTranslator get() = get()

    private fun title(id: String) = FieldKey("x", id, TextVariantKind.ITEM, TranslatedField.TITLE)

    private fun TestScope.show(graph: TestGraph, id: String, language: String? = "en", asked: Boolean = false, from: String? = null, text: String = "Title $id", key: FieldKey = title(id)): Job = launch(UnconfinedTestDispatcher(testScheduler)) { graph.fields.watch(key, asked, from) { FieldText(text, language) } }

    private suspend fun TestGraph.await(id: String, status: FieldStatus): FieldTranslation = assertNotNull(fields.state(title(id)).first { it?.status == status })

    private suspend fun TestScope.end(graph: TestGraph) {
        coroutineContext[Job]?.children?.forEach { it.cancel() }
        graph.stop()
        graph.db.close()
    }

    @Test fun titlesAreTranslatedHereOneByOneWithNoRequestAndNoCount() = runTest {
        val graph = graph()
        show(graph, "1")
        show(graph, "2")
        assertEquals("Title 1 pt-BR", graph.await("1", FieldStatus.DONE).shown)
        assertEquals("Title 2 pt-BR", graph.await("2", FieldStatus.DONE).shown)
        assertEquals(listOf("Title 1", "Title 2"), translator.texts)
        assertEquals(listOf(LanguagePair("en", "pt-BR") to "/models".toPath()), translator.loaded)
        assertEquals(0, requests)
        assertEquals("", graph.prefs.prefValue(AiUsagePref))
        assertEquals(emptyList(), graph.db.translationUsage().since("").first())
        val saved = graph.db.translationHistory().page(limit = 10, offset = 0).first()
        assertEquals(listOf(DEVICE_PROVIDER, "This device", "TinyTranslate", null), listOf(saved.providerId, saved.provider, saved.model, saved.credentialAlias))
        end(graph)
    }

    @Test fun theModelIsGivenBackWhenNothingIsTranslatedForAWhile() = runTest {
        val graph = graph()
        show(graph, "1")
        graph.await("1", FieldStatus.DONE)
        assertEquals(1, translator.open)
        testScheduler.advanceTimeBy(29.seconds)
        show(graph, "2")
        graph.await("2", FieldStatus.DONE)
        assertEquals(1, translator.loaded.size)
        testScheduler.advanceTimeBy(31.seconds)
        assertEquals(0, translator.open)
        show(graph, "3")
        graph.await("3", FieldStatus.DONE)
        assertEquals(2, translator.loaded.size)
        end(graph)
    }

    @Test fun onlyOneDirectionIsInMemory() = runTest {
        val graph = graph(english, ModelPair("ja", "pt"))
        show(graph, "1")
        graph.await("1", FieldStatus.DONE)
        show(graph, "2", language = "ja-JP")
        graph.await("2", FieldStatus.DONE)
        assertEquals(listOf("en", "ja"), translator.loaded.map { it.first.source })
        assertEquals(1, translator.open)
        end(graph)
    }

    @Test fun theModelsNameOfALanguageKeepsTheVariantOfItsTag() = runTest {
        val graph = graph(ModelPair("no", "pt"))
        show(graph, "1", language = "nb-NO")
        assertEquals("nb-NO", graph.await("1", FieldStatus.DONE).language)
        assertEquals(LanguagePair("no", "pt-BR"), translator.loaded.single().first)
        end(graph)
    }

    @Test fun aMeteredConnectionDoesNotMatter() = runTest {
        val graph = graph()
        graph.device.metered.value = true
        show(graph, "1")
        assertEquals("Title 1 pt-BR", graph.await("1", FieldStatus.DONE).shown)
        end(graph)
    }

    @Test fun onDemandWaitsForAPressAlsoOfADescription() = runTest {
        val graph = graph()
        graph.prefs.set(AiTitlesPref, "manual")
        graph.prefs.set(AiDescriptionsPref, "manual")
        val description = title("1").copy(field = TranslatedField.DESCRIPTION)
        show(graph, "1", text = "About it", key = description)
        assertNull(assertNotNull(graph.fields.state(description).first { it?.status == FieldStatus.OFFERED }).need)
        graph.fields.translate(description, "Title 1")
        assertEquals("About it pt-BR", graph.fields.state(description).first { it?.status == FieldStatus.DONE }?.shown)
        end(graph)
    }

    @Test fun aLanguageWithoutFilesWaitsForItsDownload() = runTest {
        val graph = graph()
        val japanese = ModelPair("ja", "pt")
        show(graph, "1", language = "ja")
        assertEquals(DeviceNeed.FILES, graph.await("1", FieldStatus.OFFERED).need)
        graph.get<DeviceLanguages>().download("ja", "pt-BR")
        graph.fields.translate(title("1"), "Title 1")
        graph.await("1", FieldStatus.RUNNING)
        models.fail(japanese, ModelProblem.STOPPED)
        val failed = graph.await("1", FieldStatus.FAILED)
        assertEquals(TranslationFailure.NOT_DOWNLOADED to DeviceNeed.FILES, failed.failure to failed.need)
        models.download(japanese)
        graph.await("1", FieldStatus.RUNNING)
        models.arrive(japanese)
        assertEquals("Title 1 pt-BR", graph.await("1", FieldStatus.DONE).shown)
        assertEquals(listOf("Title 1"), translator.texts)
        end(graph)
    }

    @Test fun aTextThatWaitsForItsFilesCanBeCancelled() = runTest {
        val graph = graph()
        show(graph, "1", language = "ja")
        graph.await("1", FieldStatus.OFFERED)
        graph.get<DeviceLanguages>().download("ja", "pt-BR")
        graph.fields.translate(title("1"), "Title 1")
        graph.await("1", FieldStatus.RUNNING)
        graph.fields.cancel(title("1"))
        graph.await("1", FieldStatus.OFFERED)
        models.arrive(ModelPair("ja", "pt"))
        assertNull(graph.fields.state(title("1")).first { it?.need == null }?.shown)
        advanceTimeBy(5.seconds)
        assertEquals(emptyList(), translator.texts)
        end(graph)
    }

    @Test fun aTextOfNoStatedLanguageAsksForIt() = runTest {
        val graph = graph()
        show(graph, "1", language = null)
        assertEquals(DeviceNeed.LANGUAGE, graph.await("1", FieldStatus.OFFERED).need)
        graph.fields.translate(title("1"), "Title 1")
        assertEquals(DeviceNeed.LANGUAGE, graph.await("1", FieldStatus.OFFERED).need)
        graph.fields.translate(title("1"), "Title 1", from = "en")
        val done = graph.await("1", FieldStatus.DONE)
        assertEquals("Title 1 pt-BR" to "en", done.shown to done.language)
        // the rest of a page the person asked for is of the language they named
        show(graph, "2", language = null, asked = true, from = "en")
        assertEquals("Title 2 pt-BR", graph.await("2", FieldStatus.DONE).shown)
        end(graph)
    }

    @Test fun aTranslationIsMadeAgainOnceItsFilesAreBack() = runTest {
        val graph = graph()
        show(graph, "1")
        val first = assertNotNull(graph.await("1", FieldStatus.DONE).entry)
        translator.reply = { text, _ -> "$text again" }
        models.remove("en")
        val lacking = assertNotNull(graph.fields.state(title("1")).first { it?.need != null })
        assertEquals(DeviceNeed.FILES to "Title 1 pt-BR", lacking.need to lacking.shown)
        // its files alone change nothing: nobody asked for it again
        models.arrive(english)
        assertEquals(first, assertNotNull(graph.fields.state(title("1")).first { it?.need == null }).entry)
        models.remove("en")
        graph.fields.state(title("1")).first { it?.need != null }
        models.download(english)
        graph.fields.translate(title("1"), "Title 1")
        // the old one stays on screen meanwhile, also when the download fails
        assertEquals("Title 1 pt-BR", graph.await("1", FieldStatus.RUNNING).shown)
        models.fail(english, ModelProblem.STOPPED)
        val failed = graph.await("1", FieldStatus.DONE)
        assertEquals(listOf(TranslationFailure.NOT_DOWNLOADED, DeviceNeed.FILES, "Title 1 pt-BR"), listOf(failed.failure, failed.need, failed.shown))
        models.download(english)
        graph.fields.translate(title("1"), "Title 1")
        graph.await("1", FieldStatus.RUNNING)
        models.arrive(english)
        assertEquals("Title 1 again", graph.await("1", FieldStatus.DONE).shown)
        advanceTimeBy(5.seconds)
        assertEquals(listOf("Title 1", "Title 1"), translator.texts)
        end(graph)
    }

    @Test fun whatAServerTranslatedFromNoStatedLanguageAsksForItToBeMadeAgainHere() = runTest {
        val graph = graph()
        val providers = graph.get<TranslationProviders>()
        providers.save(ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1"))
        providers.choose(providers.saved.first().last().id)
        show(graph, "1", language = null)
        graph.await("1", FieldStatus.OFFERED)
        graph.fields.translate(title("1"), "Title 1")
        assertNull(graph.await("1", FieldStatus.DONE).need)
        providers.choose(DEVICE_PROVIDER)
        assertEquals("from the server", graph.fields.state(title("1")).first { it?.need == DeviceNeed.LANGUAGE }?.shown)
        graph.fields.translate(title("1"), "Title 1", from = "en")
        val again = assertNotNull(graph.fields.state(title("1")).first { it?.shown == "Title 1 pt-BR" && it.status == FieldStatus.DONE })
        assertEquals("en" to null, again.language to again.need)
        end(graph)
    }

    @Test fun aTranslationMadeAgainKeepsTheLanguageItsSourceStated() = runTest {
        val graph = graph()
        show(graph, "1")
        graph.await("1", FieldStatus.DONE)
        translator.reply = { text, _ -> "$text again" }
        models.remove("en")
        graph.fields.state(title("1")).first { it?.need == DeviceNeed.FILES }
        models.arrive(ModelPair("ja", "pt"))
        // the page asked one question for this title and a description of no stated language
        graph.fields.translate(title("1"), "Title 1", from = "ja")
        advanceTimeBy(5.seconds)
        assertEquals(listOf("Title 1"), translator.texts)
        models.arrive(english)
        val again = assertNotNull(graph.fields.state(title("1")).first { it?.shown == "Title 1 again" && it.status == FieldStatus.DONE })
        assertEquals("en", again.language)
        end(graph)
    }

    @Test fun aLanguageNoModelReadsIsNotOffered() = runTest {
        val graph = graph()
        show(graph, "1", language = "tlh")
        show(graph, "2")
        graph.await("2", FieldStatus.DONE)
        assertNull(graph.fields.stateNow(title("1")))
        graph.prefs.set(OtherLanguagesPref, "ko")
        show(graph, "3", language = null)
        graph.fields.state(title("2")).first { it == null }
        assertNull(graph.fields.stateNow(title("3")))
        end(graph)
    }

    @Test fun aTextItCannotTranslateLeavesTheOthersAlone() = runTest {
        val graph = graph()
        translator.reply = { text, _ -> "$text!".takeIf { text != "Title 1" } }
        show(graph, "1")
        show(graph, "2")
        assertEquals(TranslationFailure.DEVICE, graph.await("1", FieldStatus.FAILED).failure)
        assertEquals("Title 2!", graph.await("2", FieldStatus.DONE).shown)
        translator.reply = { text, _ -> "$text again" }
        graph.fields.translate(title("1"), "Title 1")
        assertEquals("Title 1 again", graph.await("1", FieldStatus.DONE).shown)
        end(graph)
    }

    @Test fun filesThatDoNotLoadPauseItUntilTheyChange() = runTest {
        val graph = graph()
        translator.loads = false
        show(graph, "1")
        assertEquals(TranslationFailure.DEVICE, graph.await("1", FieldStatus.FAILED).failure)
        show(graph, "2")
        assertEquals(TranslationFailure.DEVICE, graph.await("2", FieldStatus.FAILED).failure)
        assertEquals(1, translator.loaded.size)
        translator.loads = true
        models.arrive(ModelPair("ja", "pt"))
        graph.await("2", FieldStatus.DONE)
        assertEquals(1, translator.loaded.count { it.first.source == "ja" } + 1)
        end(graph)
    }

    @Test fun aServerInUseTakesOverAndThisDeviceStays() = runTest {
        val graph = graph()
        val providers = graph.get<TranslationProviders>()
        translator.loads = false
        show(graph, "1")
        graph.await("1", FieldStatus.FAILED)
        providers.save(ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1"))
        assertEquals(0, requests)
        providers.choose(providers.saved.first().last().id)
        assertEquals("from the server", graph.await("1", FieldStatus.DONE).shown)
        assertEquals(1, requests)
        end(graph)
    }

    @Test fun titlesHereAndDescriptionsOnAServerEachKeepTheirOwnRules() = runTest {
        val graph = graph()
        val providers = graph.get<TranslationProviders>()
        providers.save(ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1"))
        val home = providers.saved.first().last().id
        providers.choose(home, listOf(TranslatedField.DESCRIPTION), automatic = true)
        val description = title("1").copy(field = TranslatedField.DESCRIPTION)
        show(graph, "1")
        show(graph, "1", text = "About 1", key = description)
        assertEquals("Title 1 pt-BR", graph.await("1", FieldStatus.DONE).shown)
        assertEquals("from the server", graph.fields.state(description).first { it?.status == FieldStatus.DONE }?.shown)
        assertEquals(listOf("Title 1"), translator.texts)
        assertEquals(1, requests)
        // only this device lacks the files of a language, and only a server is asked what is no translation
        show(graph, "2", language = "ja")
        assertEquals(DeviceNeed.FILES, graph.await("2", FieldStatus.OFFERED).need)
        val other = title("2").copy(field = TranslatedField.DESCRIPTION)
        show(graph, "2", language = "ja", text = "About 2", key = other)
        assertNull(graph.fields.state(other).first { it?.status == FieldStatus.DONE }?.need)
        assertEquals("Home", graph.get<AiAssistant>().provider.first { it != null })
        // a metered connection holds back only what is sent
        graph.device.metered.value = true
        show(graph, "3")
        graph.await("3", FieldStatus.DONE)
        val third = title("3").copy(field = TranslatedField.DESCRIPTION)
        show(graph, "3", text = "About 3", key = third)
        testScheduler.advanceUntilIdle()
        assertEquals(FieldStatus.OFFERED, graph.fields.stateNow(third)?.status)
        end(graph)
    }

    @Test fun theHistoryTranslatesAgainHere() = runTest {
        val graph = graph()
        val histories = graph.get<TranslationHistories>()
        show(graph, "1")
        val first = assertNotNull(graph.await("1", FieldStatus.DONE).entry)
        translator.reply = { text, _ -> "$text again" }
        histories.translateAgain(first.id)
        assertEquals("Title 1 again", graph.fields.state(title("1")).first { it?.entry?.id != first.id }?.shown)
        now += 1.minutes.inWholeMilliseconds
        models.arrive(ModelPair("ja", "pt"))
        models.remove("en")
        assertEquals(Retranslation.Failed(TranslationFailure.NOT_DOWNLOADED), histories.translateAgain(first.id))
        end(graph)
    }

    @Test fun itAnswersNoPrompt() = runTest {
        val graph = graph()
        val assistant = graph.get<AiAssistant>()
        assertNull(assistant.provider.first())
        assertEquals(AiAnswer.Failed(TranslationFailure.NO_ANSWER), assistant.ask("rules", "sentence"))
        assertEquals(emptyList(), translator.texts)
        end(graph)
    }

    @Test fun withoutFilesOrTheProgramNothingIsOffered() = runTest {
        val graph = graph()
        assertEquals(true, graph.fields.available.first())
        models.removeAll()
        assertEquals(false, graph.fields.available.first())
        models.arrive(english)
        translator.available = false
        show(graph, "1")
        assertNull(graph.fields.stateNow(title("1")))
        assertEquals("" to null, graph.fields.providerName(TranslatedField.TITLE) to graph.fields.providerId(TranslatedField.TITLE))
        end(graph)
    }
}
