package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UNKNOWN_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SECOND = 1_000L
private const val MINUTE = 60 * SECOND

/** docs/library.md#translation-providers: the lines of a subtitle track, which are translated while somebody watches. */
@OptIn(ExperimentalCoroutinesApi::class)
class SubtitleTranslatorTest {
    private val models = FakeDeviceModels()
    private val here = FakeDeviceTranslator()
    private val position = MutableStateFlow(0L)

    private val TestGraph.subtitles: SubtitleTranslator get() = get()

    private suspend fun TestGraph.rules(source: String = "x"): SubtitleRules = subtitles.rules(source).filterNotNull().first { it.provider != null }

    private suspend fun TestGraph.end() {
        stop()
        db.close()
    }

    /** One line each [every] milliseconds, named by its place. */
    private fun track(lines: Int, every: Long = SECOND, language: String = "en"): SubtitleText = SubtitleText("x", "video", "A video", { null }, language, List(lines) { TranscriptCue(it * every, (it + 1) * every, "Line $it") })

    private suspend fun TestGraph.make(text: SubtitleText, onLines: (List<String?>) -> Unit = {}): TranslationFailure? = subtitles.translate(text, rules(), position, onLines)

    @Test fun aServerGetsListsOfLinesInTheirOrder() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        var lines = emptyList<String?>()
        assertNull(graph.make(track(30)) { lines = it })
        assertEquals(List(30) { "Line $it pt" }, lines)
        assertEquals(listOf(25, 5), server.asked.map { Json.decodeFromString<List<String>>(it).size })
        // one entry holds the whole track
        val saved = graph.db.translationHistory().page(limit = 10, offset = 0).single()
        assertEquals(listOf("subtitle", "video", "A video", "en", "pt-BR"), listOf(saved.field, saved.workId, saved.titleReference, saved.sourceLanguage, saved.targetLanguage))
        assertEquals(List(30) { "Line $it pt" }, saved.result.lines())
        graph.end()
    }

    @Test fun aRequestIsNoLongerThanTheTextsThePersonAllows() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        graph.prefs.set(AiLengthPref, "20")
        graph.make(track(4))
        assertEquals(listOf("""["Line 0","Line 1"]""", """["Line 2","Line 3"]"""), server.asked)
        graph.end()
    }

    @Test fun aServerIsAskedForWhatComesInTheNextMinutesAlone() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { graph.make(track(100, every = MINUTE / 2)) }
        // 25 lines are 12 minutes and a half
        waitFor { server.asked.size == 1 }
        position.value = 7 * MINUTE
        testScheduler.runCurrent()
        assertEquals(1, server.asked.size)
        position.value = 8 * MINUTE
        waitFor { server.asked.size == 2 }
        // a jump goes on from there
        position.value = 30 * MINUTE
        waitFor { server.asked.size == 3 }
        assertEquals("Line 60", Json.decodeFromString<List<String>>(server.asked.last()).first())
        job.cancel()
        job.join()
        graph.end()
    }

    // why: Room answers on threads of its own, outside the test scheduler; a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.Default used in a body
    private suspend fun TestScope.waitFor(threads: CoroutineDispatcher = Dispatchers.Default, done: () -> Boolean) = withContext(threads) {
        withTimeout(10_000) {
            while (!done()) {
                testScheduler.runCurrent()
                delay(5)
            }
        }
    }

    @Test fun aListThatLostALineIsAskedForInHalves() = runTest {
        val server = ModelServer(this) { text ->
            val lines = if (text.startsWith("[")) Json.decodeFromString<List<String>>(text) else null
            if (lines != null && lines.size > 2) Json.encodeToString(lines.drop(1)) else inPortuguese(text)
        }
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        var lines = emptyList<String?>()
        assertNull(graph.make(track(5)) { lines = it })
        assertEquals(List(5) { "Line $it pt" }, lines)
        assertEquals(listOf(5, 2, 3), server.asked.take(3).map { Json.decodeFromString<List<String>>(it).size })
        graph.end()
    }

    @Test fun aServerThatKeepsNoListIsAskedForOneLineAfterTheOther() = runTest {
        val server = ModelServer(this) { text -> if (text.startsWith("[")) "Lines pt" else inPortuguese(text) }
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        var lines = emptyList<String?>()
        assertNull(graph.make(track(60)) { lines = it })
        assertEquals(List(60) { "Line $it pt" }, lines)
        // a few tries at lists, each shorter than the one before, and none for the rest
        val lists = server.asked.filter { it.startsWith("[") }.map { Json.decodeFromString<List<String>>(it).size }
        assertTrue(lists.size <= 6, "$lists")
        assertEquals(60, server.asked.size - lists.size)
        graph.end()
    }

    // why: a model that loses count now and then keeps it in most lists of the full length, and shorter ones cost more requests
    @Test fun aListThatIsKeptMakesUpForTheOnesThatWereNot() = runTest {
        var full = 0
        val server = ModelServer(this) { text ->
            val lines = if (text.startsWith("[")) Json.decodeFromString<List<String>>(text) else emptyList()
            if (lines.size == 25 && ++full % 2 == 1) Json.encodeToString(lines.drop(1)) else inPortuguese(text)
        }
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        var lines = emptyList<String?>()
        assertNull(graph.make(track(200)) { lines = it })
        assertEquals(List(200) { "Line $it pt" }, lines)
        assertEquals(8, full)
        graph.end()
    }

    @Test fun whatThePersonDeletesMeanwhileStaysDeleted() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        var lines = emptyList<String?>()
        val history = graph.db.translationHistory()
        server.reply = { text ->
            if (server.asked.size == 2) history.clear()
            inPortuguese(text)
        }
        assertNull(graph.make(track(60)) { lines = it })
        assertTrue(lines.none { it == null })
        assertEquals(3, server.asked.size)
        assertEquals(emptyList(), history.page(limit = 10, offset = 0))
        graph.end()
    }

    @Test fun aServerThatDoesNotAnswerIsAskedAgainAndThenItIsSaid() = runTest {
        var down = 1
        val server = ModelServer(this) { text -> if (down-- > 0) null else inPortuguese(text) }
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        assertNull(graph.make(track(2)))
        assertEquals(2, server.asked.size)
        down = Int.MAX_VALUE
        assertEquals(TranslationFailure.NO_ANSWER, graph.make(track(3)))
        assertEquals(2 + 3, server.asked.size)
        graph.end()
    }

    @Test fun whatWasMadeIsTakenUpWhereItStopped() = runTest {
        val held = CompletableDeferred<Unit>()
        var asked = 0
        val server = ModelServer(this) { text ->
            if (++asked == 2) {
                held.complete(Unit)
                awaitCancellation()
            }
            inPortuguese(text)
        }
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        val first = launch(UnconfinedTestDispatcher(testScheduler)) { graph.make(track(30)) }
        held.await()
        first.cancel()
        first.join()
        val seen = mutableListOf<List<String?>>()
        assertNull(graph.make(track(30)) { seen += it })
        assertEquals(25, seen.first().count { it != null })
        assertEquals(listOf("Line 25", "Line 26", "Line 27", "Line 28", "Line 29"), Json.decodeFromString<List<String>>(server.asked.last()))
        assertEquals(1, graph.db.translationHistory().page(limit = 10, offset = 0).size)
        graph.end()
    }

    // why: SFW mode goes by the rating the entry was kept with, and the page that gives it can come after the lines did
    @Test fun theStricterRatingOfTheWorkStaysWithWhatIsKept() = runTest {
        val held = CompletableDeferred<Unit>()
        val server = ModelServer(this)
        server.reply = { text ->
            if (server.asked.size == 2) {
                held.complete(Unit)
                awaitCancellation()
            }
            inPortuguese(text)
        }
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        val history = graph.db.translationHistory()
        suspend fun kept() = history.page(limit = 10, offset = 0).single().contentRating
        var rating: ContentRating? = ContentRating.SAFE
        val text = track(30).copy(work = { WorkInfo(ContentType.VIDEO, rating = rating) })
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { graph.make(text) }
        held.await()
        assertEquals(ContentRating.SAFE, kept())
        rating = ContentRating.EROTICA
        job.cancel()
        job.join()
        assertEquals(ContentRating.EROTICA, kept())
        // it goes on before its page is there
        rating = ContentRating.SAFE
        assertNull(graph.make(text))
        assertEquals(ContentRating.EROTICA, kept())
        graph.end()
    }

    @Test fun thisDeviceTakesOneLineAfterTheOtherToTheEnd() = runTest {
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = true, models, here)
        position.value = 20 * MINUTE
        assertNull(graph.make(track(60, every = MINUTE)))
        // what is about to be said first, and then what was
        assertEquals((20 until 60).toList() + (0 until 20), here.texts.map { it.removePrefix("Line ").toInt() })
        graph.end()
    }

    @Test fun thisDeviceShowsEachLineAndFollowsAJumpAtOnce() = runTest {
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = true, models, here)
        val made = mutableListOf<Int>()
        assertNull(
            graph.make(track(60, every = MINUTE)) { lines ->
                made += lines.count { it != null }
                if (made.last() == 3) position.value = 40 * MINUTE
            },
        )
        assertEquals((0..60).toList(), made)
        assertEquals(listOf("Line 0", "Line 1", "Line 2", "Line 40"), here.texts.take(4))
        graph.end()
    }

    @Test fun aLineThisDeviceCannotMakeStaysAsItIsSaid() = runTest {
        here.reply = { text, languages -> if (text == "Line 1") null else "$text ${languages.target}" }
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = true, models, here)
        var lines = emptyList<String?>()
        assertNull(graph.make(track(3)) { lines = it })
        assertEquals(listOf("Line 0 pt-BR", "Line 1", "Line 2 pt-BR"), lines)
        graph.end()
    }

    @Test fun modelsThatDoNotLoadEndIt() = runTest {
        here.loads = false
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = true, models, here)
        assertEquals(TranslationFailure.DEVICE, graph.make(track(3)))
        assertEquals(emptyList(), graph.db.translationHistory().page(limit = 10, offset = 0))
        graph.end()
    }

    @Test fun linesWithoutWordsAreLeftAlone() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        var lines = emptyList<String?>()
        val cues = listOf("♪♪", "Hi,\nyou").mapIndexed { i, text -> TranscriptCue(i * SECOND, (i + 1) * SECOND, text) }
        graph.make(track(0).copy(cues = cues)) { lines = it }
        assertEquals(listOf("Hi, you"), server.asked)
        assertEquals(listOf("♪♪", "Hi, you pt"), lines)
        graph.end()
    }

    @Test fun whatThisDeviceLacksIsSaid() = runTest {
        val graph = deviceGraph(TranslatedField.SUBTITLE, automatic = true, models, here)
        val rules = graph.rules()
        fun standing(language: String, by: SubtitleRules = rules) = graph.subtitles.standing(language, by)
        assertEquals(SubtitleStanding.Ready, standing("en-US"))
        assertEquals(SubtitleStanding.Lacks(DeviceNeed.LANGUAGE), standing(UNKNOWN_LANGUAGE))
        assertEquals(SubtitleStanding.Lacks(DeviceNeed.FILES), standing("ja"))
        assertEquals(SubtitleStanding.Never, standing("eu"))
        models.download(ModelPair("ja", "pt"))
        val coming = graph.subtitles.rules("x").filterNotNull().first { it.here?.coming?.isNotEmpty() == true }
        assertEquals(SubtitleStanding.Lacks(DeviceNeed.FILES, coming = true), standing("ja", coming))
        graph.end()
    }

    @Test fun nothingIsTranslatedWhereThePersonOrTheTermsSaySo() = runTest {
        val graph = ModelServer(this).graph(TranslatedField.SUBTITLE, automatic = false)
        assertEquals(false, graph.rules().automatic)
        assertNull(graph.subtitles.rules(TELEGRAM_SOURCE).first())
        graph.prefs.set(sourceAiPref("x"), AI_FOR_SOURCE_NEVER)
        assertNull(graph.subtitles.rules("x").first { it == null })
        graph.prefs.set(sourceAiPref("x"), AI_FOR_SOURCE_DEFAULT)
        graph.get<TranslationProviders>().choose(null, listOf(TranslatedField.SUBTITLE))
        assertNull(graph.subtitles.rules("x").filterNotNull().first().provider)
        graph.prefs.set(AiEnabledPref, false)
        assertNull(graph.subtitles.rules("x").first { it == null })
        graph.end()
    }

    @Test fun aTrackOfTheHistoryIsTranslatedAnew() = runTest {
        val server = ModelServer(this)
        val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
        graph.make(track(30))
        val before = graph.db.translationHistory().page(limit = 10, offset = 0).single()
        server.reply = { text -> Json.encodeToString(Json.decodeFromString<List<String>>(text).map { "$it anew" }) }
        val done = assertIs<Retranslation.Done>(graph.get<TranslationHistories>().translateAgain(before.id))
        val after = graph.db.translationHistory().page(limit = 10, offset = 0).first { it.id == done.id }
        assertEquals(List(30) { "Line $it anew" }, after.result.lines())
        assertEquals(before.workId, after.workId)
        server.reply = { null }
        assertEquals(TranslationFailure.NO_ANSWER, assertIs<Retranslation.Failed>(async { graph.get<TranslationHistories>().translateAgain(before.id) }.await()).reason)
        graph.end()
    }

    @Test fun nothingMoreOfATrackMadeAnewIsSentOnceItIsTurnedOff() = runTest {
        val ways = listOf<suspend TestGraph.() -> Unit>(
            { prefs.set(AiEnabledPref, false) },
            { prefs.set(sourceAiPref("x"), AI_FOR_SOURCE_NEVER) },
            { get<TranslationProviders>().choose(null, listOf(TranslatedField.SUBTITLE)) },
        )
        ways.forEach { turnOff ->
            val server = ModelServer(this)
            val graph = server.graph(TranslatedField.SUBTITLE, automatic = true)
            graph.make(track(30))
            val before = graph.db.translationHistory().page(limit = 10, offset = 0).single()
            server.asked.clear()
            server.reply = { text -> inPortuguese(text).also { graph.turnOff() } }
            assertEquals(Retranslation.Failed(TranslationFailure.NO_ANSWER), graph.get<TranslationHistories>().translateAgain(before.id))
            // the first list was on its way by then, and the other 5 lines stay here
            assertEquals(listOf(25), server.asked.map { Json.decodeFromString<List<String>>(it).size })
            assertEquals(before, graph.db.translationHistory().page(limit = 10, offset = 0).single())
            graph.end()
        }
    }
}
