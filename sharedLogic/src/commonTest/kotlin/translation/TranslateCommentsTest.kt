package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceLanguages
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.LanguagePair
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

/** docs/library.md#translation-providers: the comments of an item, whose source never says what language each is in. */
@OptIn(ExperimentalCoroutinesApi::class)
class TranslateCommentsTest {
    private val models = FakeDeviceModels()
    private val here = FakeDeviceTranslator()

    private val TestGraph.translator: MetadataTranslator get() = get()

    private fun comment(id: String) = FieldKey("x", "video", TextVariantKind.ITEM, TranslatedField.COMMENT, id)

    private fun TestScope.show(graph: TestGraph, id: String, assumed: String? = "en", text: String = "Comment $id"): Job = launch(UnconfinedTestDispatcher(testScheduler)) { graph.translator.watch(comment(id)) { FieldText(text, null, title = "A video", assumed = assumed) } }

    private suspend fun TestGraph.await(id: String, status: FieldStatus): FieldTranslation = assertNotNull(translator.state(comment(id)).first { it?.status == status })

    private suspend fun TestScope.end(graph: TestGraph) {
        coroutineContext[Job]?.children?.forEach { it.cancel() }
        graph.stop()
        graph.db.close()
    }

    @Test fun commentsOnScreenGoInOneRequestThatNamesNoLanguage() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.COMMENT, automatic = true)
        listOf("1", "2").forEach { show(graph, it) }
        assertEquals("Comment 1 pt", graph.await("1", FieldStatus.DONE).shown)
        assertEquals("Comment 2 pt", graph.await("2", FieldStatus.DONE).shown)
        assertEquals(listOf("""["Comment 1","Comment 2"]"""), server.asked)
        val saved = graph.db.translationHistory().page(limit = 10, offset = 0)
        // the history has the item each is a comment of
        assertEquals(List(2) { listOf("comment", "video", "A video", "und") }, saved.map { listOf(it.field, it.workId, it.titleReference, it.sourceLanguage) })
        end(graph)
    }

    @Test fun onDemandEachCommentWaitsForItsOwnPress() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.COMMENT, automatic = false)
        listOf("1", "2").forEach { show(graph, it) }
        graph.await("2", FieldStatus.OFFERED)
        graph.await("1", FieldStatus.OFFERED)
        graph.translator.translate(comment("1"), "A video")
        assertEquals("Comment 1 pt", graph.await("1", FieldStatus.DONE).shown)
        assertEquals(FieldStatus.OFFERED, graph.translator.stateNow(comment("2"))?.status)
        assertEquals(listOf("Comment 1"), server.asked)
        end(graph)
    }

    @Test fun theLinesOfACommentStay() = runTest {
        val graph = ModelServer(this).graph(TranslatedField.COMMENT, automatic = true)
        show(graph, "1", text = "One\n\ntwo")
        assertEquals("One\n\ntwo pt", graph.await("1", FieldStatus.DONE).shown)
        end(graph)
    }

    @Test fun commentsOfAVideoInALanguageTheyReadAreNotOffered() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.COMMENT, automatic = true)
        show(graph, "own", assumed = "pt-PT")
        show(graph, "1", assumed = null)
        graph.await("1", FieldStatus.DONE)
        assertNull(graph.translator.stateNow(comment("own")))
        assertEquals(listOf("Comment 1"), server.asked)
        end(graph)
    }

    @Test fun nobodyTranslatesCommentsUntilChosen() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.TITLE, automatic = true)
        show(graph, "1")
        advanceTimeBy(5.seconds)
        assertNull(graph.translator.stateNow(comment("1")))
        assertEquals(emptyList(), server.asked)
        end(graph)
    }

    @Test fun thisDeviceTakesACommentToBeInTheLanguageOfTheVideo() = runTest {
        val graph = deviceGraph(TranslatedField.COMMENT, automatic = true, models, here)
        show(graph, "1")
        assertEquals("Comment 1 pt-BR", graph.await("1", FieldStatus.DONE).shown)
        assertEquals(LanguagePair("en", "pt-BR"), here.loaded.single().first)
        end(graph)
    }

    @Test fun thisDeviceAsksForALanguageThatNothingTells() = runTest {
        val graph = deviceGraph(TranslatedField.COMMENT, automatic = false, models, here)
        val shown = show(graph, "1", assumed = null)
        assertEquals(DeviceNeed.LANGUAGE, graph.await("1", FieldStatus.OFFERED).need)
        graph.translator.translate(comment("1"), "A video", from = "en")
        assertEquals("Comment 1 pt-BR", graph.await("1", FieldStatus.DONE).shown)
        shown.cancel()
        // the screen gives the language they named to the others
        show(graph, "2", assumed = "ja")
        assertEquals(DeviceNeed.FILES to "ja", graph.await("2", FieldStatus.OFFERED).let { it.need to it.language })
        graph.get<DeviceLanguages>().download("ja", "pt-BR")
        graph.translator.translate(comment("2"), "A video")
        models.arrive(ModelPair("ja", "pt"))
        assertEquals("Comment 2 pt-BR", graph.await("2", FieldStatus.DONE).shown)
        end(graph)
    }
}
