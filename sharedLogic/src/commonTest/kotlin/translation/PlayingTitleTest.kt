package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.titled
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** docs/player.md: the title of what plays in the system's own controls. */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayingTitleTest {
    private val asked = mutableListOf<String>()

    private suspend fun TestScope.graph(): TestGraph {
        val http = HttpClient(MockEngine) {
            followRedirects = false
            engine {
                dispatcher = UnconfinedTestDispatcher(testScheduler)
                addHandler { request ->
                    asked += request.body.toByteArray().decodeToString()
                    respond("""{"model":"m1","choices":[{"message":{"content":"Maré baixa"}}]}""")
                }
            }
        }
        return testGraph(http, dispatcher = UnconfinedTestDispatcher(testScheduler)).also {
            it.prefs.set(AiEnabledPref, true)
            it.prefs.set(KeptLanguagesPref, "pt")
            it.prefs.set(OtherLanguagesPref, "pt-BR")
            it.get<TranslationProviders>().save(ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1"))
        }
    }

    private val entry = EntryRef("m", "Lighthouse", section = 1, number = 2.0)

    private fun playing(rating: ContentRating? = null) = NowPlaying(
        PlayItem("x", "v", ContentType.VIDEO, "Low water", "https://x.test/v", "ch", "Harbor", contentRating = rating),
        loading = false,
        entryRef = entry,
        detail = Detail(Item("v", ContentType.VIDEO, "Low water", "https://x.test/v", textLanguage = "en")),
    )

    @Test fun itIsTranslatedAndGoesBackWithTheItem() = runTest {
        val graph = graph()
        val now = MutableStateFlow<NowPlaying?>(playing())
        val titles = mutableListOf<PlayingTitle?>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { graph.get<MetadataTranslator>().playingTitle(now, flowOf(ContentGate())).toList(titles) }
        graph.get<MetadataTranslator>().playingTitle(now, flowOf(ContentGate())).first { it?.shown == "Maré baixa" }
        assertEquals(listOf<PlayingTitle?>(PlayingTitle("Low water", "Low water"), PlayingTitle("Low water", "Maré baixa")), titles.toList())
        val kept = graph.db.translationHistory().page(limit = 1, offset = 0).single()
        assertEquals(listOf(entry, "ch", "Harbor"), listOf(kept.entry, kept.creatorId, kept.creatorName))
        now.value = null
        assertNull(titles.last())
        job.cancel()
        graph.stop()
        graph.db.close()
    }

    @Test fun aPartKeepsItsOwnTitleAfterTheTranslation() {
        val item = playing().item
        val detail = Detail(Item("v", ContentType.VIDEO, "Low water", "https://x.test/v"), parts = listOf(Part("p1", "Morning"), Part("p2", "Night")))
        val title = PlayingTitle("Low water", "Maré baixa")
        assertEquals("Maré baixa · Night", title.over(titled(item, detail, partIndex = 1).title))
        assertEquals("Maré baixa", title.over(titled(item, detail, partIndex = null).title))
    }

    @Test fun theTitleOfAnotherItemIsLeftAlone() {
        val title = PlayingTitle("Low water", "Maré baixa")
        assertNull(title.over("High water"))
        assertNull(title.over("Low waters"))
    }

    @Test fun whatTheGateCoversIsNotSent() = runTest {
        val graph = graph()
        val gate = ContentGate(sfwMode = true, style = SfwStyle.BLUR, max = ContentRating.PORNOGRAPHIC)
        val titles = mutableListOf<PlayingTitle?>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { graph.get<MetadataTranslator>().playingTitle(flowOf(playing(ContentRating.EROTICA)), flowOf(gate)).toList(titles) }
        advanceTimeBy(5_000)
        assertEquals(listOf<PlayingTitle?>(PlayingTitle("Low water", "Low water")), titles.toList())
        assertEquals(emptyList(), asked)
        job.cancel()
        graph.stop()
        graph.db.close()
    }
}
