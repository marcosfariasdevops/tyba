package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

@OptIn(ExperimentalCoroutinesApi::class)
class MetadataTranslatorTest {
    /** A model that answers "<text> pt", or whatever [reply] makes of the text sent; [asked] holds each request's text and [hosts] where it went. */
    private class Model(test: TestScope, var reply: suspend (String) -> String? = ::translated) {
        val asked = mutableListOf<String>()
        val hosts = mutableListOf<String>()
        val http = HttpClient(MockEngine) {
            followRedirects = false
            engine {
                dispatcher = UnconfinedTestDispatcher(test.testScheduler)
                addHandler { request ->
                    if (request.method == HttpMethod.Get) return@addHandler respond("", HttpStatusCode.NotFound)
                    val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
                    val text = body.getValue("messages").jsonArray.last().jsonObject.getValue("content").jsonPrimitive.content
                    asked += text
                    hosts += request.url.host
                    val answer = reply(text)
                    if (answer == null) respond("", HttpStatusCode.InternalServerError) else respond("""{"model":"m1","choices":[{"message":{"content":${JsonPrimitive(answer)}}}]}""")
                }
            }
        }
    }

    private suspend fun TestScope.graph(model: Model, clock: () -> Long = { 1_000 }): TestGraph = testGraph(model.http, dispatcher = UnconfinedTestDispatcher(testScheduler), clock = clock).also {
        it.prefs.set(AiEnabledPref, true)
        it.prefs.set(KeptLanguagesPref, "pt")
        it.prefs.set(OtherLanguagesPref, "pt-BR")
        it.get<TranslationProviders>().save(ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1"))
    }

    private val TestGraph.translator: MetadataTranslator get() = get()

    private suspend fun MetadataTranslator.await(key: FieldKey, status: FieldStatus) = assertNotNull(state(key).first { it?.status == status })

    private fun title(id: String, source: String = "x") = FieldKey(source, id, TextVariantKind.ITEM, TranslatedField.TITLE)

    private fun TestScope.show(graph: TestGraph, id: String, text: String = "Title $id", asked: Boolean = false, source: String = "x"): Job = launch(UnconfinedTestDispatcher(testScheduler)) { graph.translator.watch(title(id, source), asked) { FieldText(text, "en") } }

    private suspend fun TestGraph.end() {
        stop()
        db.close()
    }

    @Test fun titlesOnScreenGoInOneRequestAndTheSameTextOnce() = runTest {
        val model = Model(this)
        val graph = graph(model)
        val shown = listOf("1", "2").map { show(graph, it) } + show(graph, "3", text = "Title 1")
        assertEquals("Title 1 pt", graph.translator.await(title("1"), FieldStatus.DONE).shown)
        assertEquals("Title 2 pt", graph.translator.await(title("2"), FieldStatus.DONE).shown)
        assertEquals("Title 1 pt", graph.translator.await(title("3"), FieldStatus.DONE).shown)
        assertEquals(listOf("""["Title 1","Title 2"]"""), model.asked)
        assertEquals(1, translationCount(graph.prefs.prefValue(AiUsagePref)))
        val saved = graph.db.translationHistory().page(limit = 10, offset = 0)
        assertEquals(setOf("Title 1", "Title 2"), saved.map { it.titleReference }.toSet())
        assertEquals(setOf("Home"), saved.map { it.provider }.toSet())
        shown.forEach { it.cancel() }
        // a saved result shows with no request, and a changed title is a new text
        val again = listOf(show(graph, "1"), show(graph, "2", text = "New title"))
        assertEquals("New title pt", graph.translator.state(title("2")).first { it?.shown == "New title pt" }?.shown)
        assertEquals(2, model.asked.size)
        again.forEach { it.cancel() }
        graph.end()
    }

    private fun TranslationHistory.work() = WorkInfo(workType, workCover, workUrl, contentRating, entry, creatorId, creatorName)

    @Test fun historyKeepsTheProviderAndTheWork() = runTest {
        val graph = graph(Model(this))
        val work = WorkInfo(ContentType.COMIC, "https://x/cover", "https://x/work", ContentRating.SUGGESTIVE, EntryRef("s", "Series", number = 5.0), "c", "Creator")
        val shown = launch(UnconfinedTestDispatcher(testScheduler)) { graph.translator.watch(title("1")) { graph.translator.cardText(title("1"), "Title 1", work).copy(language = "en") } }
        val entry = assertNotNull(graph.translator.await(title("1"), FieldStatus.DONE).entry)
        assertEquals(work, entry.work())
        assertEquals(graph.get<TranslationProviders>().saved.first().single().id, entry.providerId)
        // a press names the work too, since the text it asks for may not be watched any more
        val pressed = work.copy(cover = null)
        graph.translator.translate(title("1"), "Title 1", pressed)
        val again = assertNotNull(graph.translator.state(title("1")).first { it?.status == FieldStatus.DONE && it.entry?.id != entry.id }?.entry)
        assertEquals(pressed, again.work())
        assertEquals(again, graph.db.translationHistory().byId(again.id))
        shown.cancel()
        graph.end()
    }

    @Test fun anEntryLeavesTheHistoryAfter90DaysWithItsSavedText() = runTest {
        var now = 200.days.inWholeMilliseconds
        val graph = graph(Model(this)) { now }
        val dao = graph.db.translationHistory()

        suspend fun put(id: String, daysAgo: Int) = dao.record(TranslationHistory(id, "x", id, "item", "title", id, id, "en", "pt", now - daysAgo.days.inWholeMilliseconds, "Home", "m1", null, null, "$id pt", "p1"), id)

        suspend fun kept(translated: String): Set<String> {
            val shown = show(graph, translated)
            graph.translator.await(title(translated), FieldStatus.DONE)
            shown.cancel()
            return dao.page(limit = 10, offset = 0).map { it.workId }.toSet()
        }
        put("old", 91)
        put("recent", 89)
        assertEquals(setOf("recent", "1"), kept("1"))
        assertNull(dao.cached("old"))
        assertNotNull(dao.cached("recent"))
        // the app may stay open for days
        now += 2.days.inWholeMilliseconds
        assertEquals(setOf("1", "2"), kept("2"))
        graph.end()
    }

    @Test fun aListTheModelDoesNotKeepToIsAskedOneByOne() = runTest {
        val model = Model(this) { if (it.startsWith("[")) "Sure! Here you go" else "$it pt" }
        val graph = graph(model)
        val shown = listOf("1", "2").map { show(graph, it) }
        assertEquals("Title 2 pt", graph.translator.await(title("2"), FieldStatus.DONE).shown)
        assertEquals(listOf("""["Title 1","Title 2"]""", "Title 1", "Title 2"), model.asked)
        shown.forEach { it.cancel() }
        graph.end()
    }

    @Test fun nothingIsAskedWhileOffOrForAKeptLanguageOrTelegram() = runTest {
        val model = Model(this)
        val graph = graph(model)
        val translator = graph.translator
        show(graph, "t", source = TELEGRAM_SOURCE)
        show(graph, "t", source = "$TELEGRAM_SOURCE#1")
        launch(UnconfinedTestDispatcher(testScheduler)) { translator.watch(title("kept")) { FieldText("Título", "pt") } }
        // the last one to be asked for says that the others had their turn
        show(graph, "1")
        translator.await(title("1"), FieldStatus.DONE)
        assertEquals(listOf("Title 1"), model.asked)
        listOf(title("t", TELEGRAM_SOURCE), title("kept")).forEach { assertNull(translator.stateNow(it)) }
        graph.prefs.set(AiEnabledPref, false)
        translator.state(title("1")).first { it == null }
        assertEquals(false, translator.available.first { !it })
        coroutineContext[Job]?.children?.forEach { it.cancel() }
        graph.end()
    }

    @Test fun textWithNoStatedLanguageWaitsForAPress() = runTest {
        val model = Model(this)
        val graph = graph(model)
        val translator = graph.translator
        val shown = launch(UnconfinedTestDispatcher(testScheduler)) { translator.watch(title("unknown")) { FieldText("Title unknown", null) } }
        assertEquals("und", translator.await(title("unknown"), FieldStatus.OFFERED).language)
        show(graph, "1")
        translator.await(title("1"), FieldStatus.DONE)
        assertEquals(listOf("Title 1"), model.asked)
        translator.translate(title("unknown"), "Title unknown")
        assertEquals("Title unknown pt", translator.await(title("unknown"), FieldStatus.DONE).shown)
        shown.cancel()
        coroutineContext[Job]?.children?.forEach { it.cancel() }
        graph.end()
    }

    @Test fun onDemandWaitsForAPressAndCanBeCancelled() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val model = Model(this) {
            started.complete(Unit)
            gate.await()
            translated(it)
        }
        val graph = graph(model)
        val translator = graph.translator
        graph.prefs.set(AiTitlesPref, "manual")
        val shown = show(graph, "1")
        translator.await(title("1"), FieldStatus.OFFERED)
        translator.translate(title("1"), "Title 1")
        started.await()
        translator.await(title("1"), FieldStatus.RUNNING)
        translator.cancel(title("1"))
        translator.await(title("1"), FieldStatus.OFFERED)
        gate.complete(Unit)
        translator.translate(title("1"), "Title 1")
        val done = translator.await(title("1"), FieldStatus.DONE)
        translator.showOriginal(title("1"), true)
        assertNull(translator.stateNow(title("1"))?.shown)
        translator.showOriginal(title("1"), false)
        assertEquals("Title 1 pt", translator.stateNow(title("1"))?.shown)
        assertEquals(listOf(done.entry?.id), graph.db.translationHistory().page(limit = 10, offset = 0).map { it.id })
        shown.cancel()
        graph.end()
    }

    @Test fun aFailurePausesAutomaticRequestsAndAPressTriesAgain() = runTest {
        val model = Model(this) { null }
        val graph = graph(model)
        val translator = graph.translator
        val first = show(graph, "1")
        assertEquals(TranslationFailure.NO_ANSWER, translator.await(title("1"), FieldStatus.FAILED).failure)
        val second = show(graph, "2")
        translator.await(title("2"), FieldStatus.FAILED)
        assertEquals(listOf("Title 1"), model.asked)
        model.reply = ::translated
        translator.translate(title("2"), "Title 2")
        translator.await(title("2"), FieldStatus.DONE)
        // a failed second try keeps the translation there is
        model.reply = { null }
        translator.translate(title("2"), "Title 2")
        assertEquals("Title 2 pt", translator.state(title("2")).first { it?.failure != null }?.shown)
        listOf(first, second).forEach { it.cancel() }
        graph.end()
    }

    @Test fun aTextThatChangesDuringItsRequestGetsItsOwnTranslation() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val model = Model(this) {
            started.complete(Unit)
            gate.await()
            translated(it)
        }
        val graph = graph(model)
        val old = show(graph, "1", text = "Old title")
        started.await()
        old.cancel()
        val shown = show(graph, "1", text = "New title")
        assertEquals("New title", graph.translator.await(title("1"), FieldStatus.RUNNING).text)
        gate.complete(Unit)
        assertEquals("New title pt", graph.translator.await(title("1"), FieldStatus.DONE).shown)
        assertEquals(listOf("Old title", "New title"), model.asked)
        shown.cancel()
        graph.end()
    }

    @Test fun aTextTranslatedWhileItWaitsToBeAskedForIsNotAskedForAgain() = runTest {
        val model = Model(this)
        val graph = graph(model)
        val shown = show(graph, "1")
        graph.translator.await(title("1"), FieldStatus.OFFERED)
        // why: a press is answered before the automatic request has waited for the text to stay on screen
        graph.translator.translate(title("1"), "Title 1")
        graph.translator.await(title("1"), FieldStatus.DONE)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("Title 1"), model.asked)
        assertEquals(1, graph.db.translationHistory().page(limit = 10, offset = 0).size)
        shown.cancel()
        graph.end()
    }

    @Test fun aSettledOrCancelledTextIsAskedAgainWhileItsBatchGoesOn() = runTest {
        val gate = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        val model = Model(this) {
            if (it == "Title 2") {
                second.complete(Unit)
                gate.await()
            }
            if (it.startsWith("[")) "Sure! Here you go" else "$it pt"
        }
        val graph = graph(model)
        val translator = graph.translator
        val shown = listOf("1", "2", "3").map { show(graph, it) }
        second.await()
        val first = translator.await(title("1"), FieldStatus.DONE).entry?.id
        translator.translate(title("1"), "Title 1")
        translator.await(title("1"), FieldStatus.RUNNING)
        translator.cancel(title("3"))
        translator.await(title("3"), FieldStatus.OFFERED)
        translator.translate(title("3"), "Title 3")
        translator.await(title("3"), FieldStatus.RUNNING)
        gate.complete(Unit)
        assertEquals("Title 3 pt", translator.await(title("3"), FieldStatus.DONE).shown)
        assertTrue(translator.await(title("1"), FieldStatus.DONE).entry?.id != first)
        shown.forEach { it.cancel() }
        graph.end()
    }

    @Test fun whatWaitsWhenARequestFailsIsNotSent() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val model = Model(this) {
            started.complete(Unit)
            gate.await()
            null
        }
        val graph = graph(model)
        val first = show(graph, "1")
        started.await()
        val second = show(graph, "2")
        graph.translator.await(title("2"), FieldStatus.RUNNING)
        gate.complete(Unit)
        assertEquals(TranslationFailure.NO_ANSWER, graph.translator.await(title("2"), FieldStatus.FAILED).failure)
        assertEquals(listOf("Title 1"), model.asked)
        listOf(first, second).forEach { it.cancel() }
        graph.end()
    }

    @Test fun onlyTheLastTitlesSeenAreRemembered() = runTest {
        val graph = graph(Model(this))
        val translator = graph.translator
        graph.prefs.set(AiTitlesPref, "manual")
        val shown = show(graph, "shown")
        translator.await(title("shown"), FieldStatus.OFFERED)
        repeat(300) {
            val job = show(graph, "$it")
            translator.await(title("$it"), FieldStatus.OFFERED)
            job.cancelAndJoin()
        }
        assertNull(translator.stateNow(title("0")))
        listOf("shown", "299").forEach { assertNotNull(translator.stateNow(title(it))) }
        shown.cancel()
        graph.end()
    }

    @Test fun theDailyLimitStopsARequestAndALongTextWaitsForAPress() = runTest {
        val model = Model(this)
        val graph = graph(model)
        val translator = graph.translator
        graph.prefs.set(AiLengthPref, "500")
        val text = "x".repeat(501)
        val long = show(graph, "long", text = text)
        assertNull(translator.await(title("long"), FieldStatus.OFFERED).failure)
        testScheduler.advanceUntilIdle()
        assertTrue(model.asked.isEmpty())
        translator.translate(title("long"), text)
        assertEquals("$text pt", translator.await(title("long"), FieldStatus.DONE).shown)
        // a page the person asked to translate goes whole
        val asked = show(graph, "asked", text = "y".repeat(501), asked = true)
        translator.await(title("asked"), FieldStatus.DONE)
        graph.prefs.set(AiDailyLimitPref, "0")
        val late = show(graph, "late")
        assertEquals(TranslationFailure.LIMIT, translator.await(title("late"), FieldStatus.FAILED).failure)
        assertEquals(2, model.asked.size)
        listOf(long, asked, late).forEach { it.cancel() }
        graph.end()
    }

    @Test fun aMeteredConnectionHoldsAutomaticTextBack() = runTest {
        val model = Model(this)
        val graph = graph(model)
        val translator = graph.translator
        val before = show(graph, "1")
        translator.await(title("1"), FieldStatus.DONE)
        graph.device.metered.value = true
        val later = show(graph, "2")
        translator.await(title("2"), FieldStatus.OFFERED)
        testScheduler.advanceUntilIdle()
        assertEquals("Title 1 pt", translator.stateNow(title("1"))?.shown)
        assertEquals(listOf("Title 1"), model.asked)
        translator.translate(title("2"), "Title 2")
        translator.await(title("2"), FieldStatus.DONE)
        // off: what is saved still shows, and nothing is offered
        graph.prefs.set(AiMeteredPref, "off")
        val none = show(graph, "3")
        testScheduler.advanceUntilIdle()
        assertNull(translator.stateNow(title("3")))
        assertEquals("Title 2 pt", translator.stateNow(title("2"))?.shown)
        graph.prefs.set(AiMeteredPref, "auto")
        translator.await(title("3"), FieldStatus.DONE)
        assertEquals(3, model.asked.size)
        listOf(before, later, none).forEach { it.cancel() }
        graph.end()
    }

    @Test fun aRetryThatWorksEndsTheWaitAfterAFailure() = runTest {
        val model = Model(this) { null }
        val graph = graph(model)
        val providers = graph.get<TranslationProviders>()
        val id = providers.saved.first().single().id
        val shown = show(graph, "1")
        graph.translator.await(title("1"), FieldStatus.FAILED)
        assertEquals(ProviderProblem.REFUSED, providers.retry(id)?.problem)
        assertEquals(FieldStatus.FAILED, graph.translator.stateNow(title("1"))?.status)
        model.reply = ::translated
        assertNull(assertNotNull(providers.retry(id)).problem)
        assertEquals("Title 1 pt", graph.translator.await(title("1"), FieldStatus.DONE).shown)
        shown.cancel()
        graph.end()
    }

    private suspend fun TestGraph.addSecond(): String = assertIs<ProviderSave.Saved>(get<TranslationProviders>().save(ProviderDraft(name = "Spare", baseUrl = "http://127.0.0.2:11434/v1", model = "m1"))).id

    @Test fun aSwitchDuringARequestThatFailsAsksTheNewProvider() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val model = Model(this) {
            started.complete(Unit)
            gate.await()
            null
        }
        val graph = graph(model)
        val translator = graph.translator
        val spare = graph.addSecond()
        val shown = show(graph, "1")
        val gone = show(graph, "2")
        started.await()
        gone.cancelAndJoin()
        graph.get<TranslationProviders>().choose(spare)
        model.reply = ::translated
        gate.complete(Unit)
        // the title that scrolled past is not sent again
        assertEquals(spare, translator.await(title("1"), FieldStatus.DONE).entry?.providerId)
        assertEquals(listOf("""["Title 1","Title 2"]""", "Title 1"), model.asked)
        assertEquals(listOf("127.0.0.1", "127.0.0.2"), model.hosts)
        translator.await(title("2"), FieldStatus.OFFERED)
        // nothing holds the next title back
        val next = show(graph, "3")
        translator.await(title("3"), FieldStatus.DONE)
        listOf(shown, next).forEach { it.cancel() }
        graph.end()
    }

    @Test fun aSwitchAfterAFailureStartsAnew() = runTest {
        val model = Model(this) { null }
        val graph = graph(model)
        val translator = graph.translator
        val providers = graph.get<TranslationProviders>()
        val home = providers.saved.first().single().id
        val spare = graph.addSecond()
        val shown = show(graph, "1")
        translator.await(title("1"), FieldStatus.FAILED)
        model.reply = ::translated
        providers.choose(spare)
        assertEquals(spare, translator.await(title("1"), FieldStatus.DONE).entry?.providerId)
        // on demand, what one provider failed at is not said of the other
        graph.prefs.set(AiTitlesPref, "manual")
        model.reply = { null }
        val asked = show(graph, "2")
        translator.await(title("2"), FieldStatus.OFFERED)
        translator.translate(title("2"), "Title 2")
        translator.await(title("2"), FieldStatus.FAILED)
        providers.choose(home)
        assertNull(translator.await(title("2"), FieldStatus.OFFERED).failure)
        listOf(shown, asked).forEach { it.cancel() }
        graph.end()
    }

    private fun description(id: String) = title(id).copy(field = TranslatedField.DESCRIPTION)

    private fun TestScope.showDescription(graph: TestGraph, id: String): Job = launch(UnconfinedTestDispatcher(testScheduler)) { graph.translator.watch(description(id)) { FieldText("About $id", "en") } }

    @Test fun eachKindOfTextGoesToItsOwnProviderAndASlowOneHoldsUpNoOther() = runTest {
        val gate = CompletableDeferred<Unit>()
        val model = Model(this) {
            if (it.startsWith("About")) gate.await()
            translated(it)
        }
        val graph = graph(model)
        val translator = graph.translator
        val spare = graph.addSecond()
        graph.get<TranslationProviders>().choose(spare, listOf(TranslatedField.DESCRIPTION), automatic = true)
        val shown = listOf(showDescription(graph, "1"))
        translator.await(description("1"), FieldStatus.RUNNING)
        testScheduler.advanceTimeBy(1_000)
        assertEquals(listOf("127.0.0.2"), model.hosts)
        val title = show(graph, "1")
        translator.await(title("1"), FieldStatus.DONE)
        assertEquals(FieldStatus.RUNNING, translator.stateNow(description("1"))?.status)
        gate.complete(Unit)
        assertEquals(spare, translator.await(description("1"), FieldStatus.DONE).entry?.providerId)
        assertEquals(listOf("127.0.0.2", "127.0.0.1"), model.hosts)
        assertEquals(listOf("Home", "Spare"), listOf(TranslatedField.TITLE, TranslatedField.DESCRIPTION).map { translator.providerName(it) })
        (shown + title).forEach { it.cancel() }
        graph.end()
    }

    @Test fun aProviderThatFailsPausesOnlyItsOwnKindOfText() = runTest {
        val model = Model(this) { text -> translated(text).takeUnless { text.startsWith("About") } }
        val graph = graph(model)
        val translator = graph.translator
        graph.get<TranslationProviders>().choose(graph.addSecond(), listOf(TranslatedField.DESCRIPTION), automatic = true)
        val shown = mutableListOf(showDescription(graph, "1"))
        translator.await(description("1"), FieldStatus.FAILED)
        shown += show(graph, "1")
        translator.await(title("1"), FieldStatus.DONE)
        // the success of one says nothing of the other, whose next text still waits
        shown += showDescription(graph, "2")
        translator.await(description("2"), FieldStatus.FAILED)
        assertEquals(listOf("About 1", "Title 1"), model.asked)
        shown.forEach { it.cancel() }
        graph.end()
    }

    @Test fun aKindThatNobodyTranslatesIsNotSent() = runTest {
        val model = Model(this)
        val graph = graph(model)
        graph.get<TranslationProviders>().choose(null, listOf(TranslatedField.TITLE))
        val shown = listOf(show(graph, "1"), showDescription(graph, "1"))
        graph.translator.await(description("1"), FieldStatus.OFFERED)
        testScheduler.advanceUntilIdle()
        assertNull(graph.translator.stateNow(title("1")))
        assertTrue(model.asked.isEmpty())
        shown.forEach { it.cancel() }
        graph.end()
    }

    @Test fun nothingIsAskedOfAServiceWithoutPermission() = runTest {
        val model = Model(this)
        val graph = graph(model)
        val providers = graph.get<TranslationProviders>()
        assertTrue(graph.translator.available.first { it })
        val service = (providers.save(ProviderDraft(name = "Router", baseUrl = "https://example.org/v1", model = "m1", external = true)) as ProviderSave.Saved).id
        providers.choose(service)
        assertFalse(graph.translator.available.first { !it })
        val shown = show(graph, "1")
        testScheduler.advanceUntilIdle()
        assertNull(graph.translator.stateNow(title("1")))
        assertTrue(model.asked.isEmpty())
        providers.allow(service, true)
        assertEquals(service, graph.translator.await(title("1"), FieldStatus.DONE).entry?.providerId)
        assertEquals("Router", graph.translator.providerName(TranslatedField.TITLE))
        shown.cancel()
        graph.end()
    }

    @Test fun anEntryTranslatedAgainShowsAndADeletedOneDoesNot() = runTest {
        val model = Model(this)
        val graph = graph(model)
        val translator = graph.translator
        val histories = graph.get<TranslationHistories>()
        graph.prefs.set(AiMeteredPref, "manual")
        val shown = show(graph, "1")
        val first = assertNotNull(translator.await(title("1"), FieldStatus.DONE).entry)
        graph.device.metered.value = true
        model.reply = { "Anew  $it" }
        val again = assertIs<Retranslation.Done>(histories.translateAgain(first.id)).id
        assertEquals("Anew Title 1", translator.state(title("1")).first { it?.entry?.id == again }?.shown)
        assertEquals(listOf(first.id, again).sorted(), histories.page(limit = 10).first().entries.map { it.id }.sorted())
        assertEquals(first.copy(id = again, result = "Anew Title 1"), histories.entry(again).first())
        // the older entry is not the one on screen
        histories.delete(first.id)
        assertEquals("Anew Title 1", translator.stateNow(title("1"))?.shown)
        histories.delete(again)
        assertEquals(FieldStatus.OFFERED to null, translator.stateNow(title("1"))?.let { it.status to it.shown })
        translator.translate(title("1"), "Title 1")
        translator.await(title("1"), FieldStatus.DONE)
        histories.clear()
        assertNull(translator.stateNow(title("1"))?.shown)
        model.reply = { null }
        translator.translate(title("1"), "Title 1")
        translator.state(title("1")).first { it?.failure != null }
        assertEquals(Retranslation.Failed(TranslationFailure.NO_ANSWER), histories.translateAgain("gone"))
        shown.cancel()
        graph.end()
    }

    @Test fun anEntryIsNotTranslatedAgainWhileAiIsOffOrAgainstARuleOfItsSource() = runTest {
        val model = Model(this)
        val graph = graph(model)
        val histories = graph.get<TranslationHistories>()
        val shown = show(graph, "1")
        val id = assertNotNull(graph.translator.await(title("1"), FieldStatus.DONE).entry).id
        val refused = Retranslation.Failed(TranslationFailure.NO_ANSWER)
        graph.translator.setSource("x", AI_FOR_SOURCE_NEVER)
        assertEquals(refused, histories.translateAgain(id))
        graph.translator.setSource("x", AI_FOR_SOURCE_DEFAULT)
        graph.prefs.set(AiEnabledPref, false)
        assertEquals(refused, histories.translateAgain(id))
        graph.prefs.set(AiEnabledPref, true)
        // with nobody chosen for titles, not even who translated them before is asked
        graph.get<TranslationProviders>().choose(null, listOf(TranslatedField.TITLE))
        assertEquals(refused, histories.translateAgain(id))
        graph.prefs.set(AiTitlesPref, AI_MODE_AUTO)
        graph.prefs.set(AiDailyLimitPref, "1")
        assertEquals(Retranslation.Failed(TranslationFailure.LIMIT), histories.translateAgain(id))
        assertEquals(1, model.asked.size)
        shown.cancel()
        graph.end()
    }

    @Test fun aSourceTurnedOffGoesBackToTheOriginal() = runTest {
        val model = Model(this)
        val graph = graph(model)
        val translator = graph.translator
        val shown = show(graph, "1", source = "x#en")
        val key = title("1", "x#en")
        translator.await(key, FieldStatus.DONE)
        assertEquals(AI_FOR_SOURCE_DEFAULT, translator.setSource("x#en", AI_FOR_SOURCE_NEVER))
        assertNull(translator.await(key, FieldStatus.OFF).shown)
        translator.setSource("x#en", AI_FOR_SOURCE_MANUAL)
        assertEquals("Title 1 pt", translator.await(key, FieldStatus.DONE).shown)
        val other = show(graph, "2", source = "x#en")
        translator.await(title("2", "x#en"), FieldStatus.OFFERED)
        assertEquals(1, model.asked.size)
        listOf(shown, other).forEach { it.cancel() }
        graph.end()
    }

    @Test fun whatIsLeftOfABatchIsNotSentOnceItsSourceIsTurnedOff() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val model = Model(this) {
            if (it == "Title 1") {
                started.complete(Unit)
                gate.await()
            }
            if (it.startsWith("[")) "Sure! Here you go" else "$it pt"
        }
        val graph = graph(model)
        val translator = graph.translator
        val shown = listOf("1", "2").map { show(graph, it) }
        started.await()
        translator.setSource("x", AI_FOR_SOURCE_NEVER)
        translator.await(title("2"), FieldStatus.OFF)
        gate.complete(Unit)
        // requests go one after the other, so this one says that the batch before it is over
        val other = show(graph, "3", source = "y")
        translator.await(title("3", "y"), FieldStatus.DONE)
        assertEquals(listOf("""["Title 1","Title 2"]""", "Title 1", "Title 3"), model.asked)
        (shown + other).forEach { it.cancel() }
        graph.end()
    }

    @Test fun aCardKnowsItsLanguageFromWhatTheSourceSent() = runTest {
        val graph = graph(Model(this))
        graph.db.textVariants().upsertAll(
            listOf(
                TextVariant("x", "s", "en", "The Lighthouse", null, 1, TextVariantKind.ITEM),
                TextVariant("x", "s", "ja", "灯台", null, 1, TextVariantKind.ITEM),
            ),
        )
        val series = title("s").copy(kind = TextVariantKind.SERIES)
        assertEquals(FieldText("The Lighthouse", "en", availableLanguages = listOf("en", "ja")), graph.translator.cardText(series, "The Lighthouse").let { it.copy(availableLanguages = it.availableLanguages.sorted()) })
        assertNull(graph.translator.cardText(series, "Another").language)
        graph.end()
    }
}

private fun translated(text: String): String = if (text.startsWith("[")) Json.encodeToString(Json.decodeFromString<List<String>>(text).map { "$it pt" }) else "$text pt"
