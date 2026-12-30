package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceModels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.ModelPair
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.koin.dsl.module

/** A chat server whose model answers "<text> pt" for a text, or for each text of a list, or whatever [reply] makes of it; null is an error of the server. [asked] holds each request's text. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class ModelServer(private val test: TestScope, var reply: suspend (String) -> String? = ::inPortuguese) {
    val asked = mutableListOf<String>()
    private val http = HttpClient(MockEngine) {
        followRedirects = false
        engine {
            dispatcher = UnconfinedTestDispatcher(test.testScheduler)
            addHandler { request ->
                if (request.method == HttpMethod.Get) return@addHandler respond("", HttpStatusCode.NotFound)
                val body = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject
                val text = body.getValue("messages").jsonArray.last().jsonObject.getValue("content").jsonPrimitive.content
                asked += text
                val answer = reply(text)
                if (answer == null) respond("", HttpStatusCode.InternalServerError) else respond("""{"model":"m1","choices":[{"message":{"content":${JsonPrimitive(answer)}}}]}""")
            }
        }
    }

    /** A graph of somebody who reads Portuguese, with this server as the provider of [field] only, translated as it shows or on demand. */
    suspend fun graph(field: TranslatedField, automatic: Boolean): TestGraph = test.readerGraph(http).also {
        val saved = it.get<TranslationProviders>().save(ProviderDraft(name = "Home", baseUrl = "http://127.0.0.1:11434/v1", model = "m1")) as ProviderSave.Saved
        it.chooseFor(saved.id, field, automatic)
    }
}

/** A graph of somebody who reads Portuguese, with this device as the provider of [field] only and [pairs] here. */
internal suspend fun TestScope.deviceGraph(field: TranslatedField, automatic: Boolean, models: FakeDeviceModels, translator: DeviceTranslator, vararg pairs: ModelPair = arrayOf(ModelPair("en", "pt"))): TestGraph = readerGraph(HttpClient(MockEngine { error("this device asks nobody") })).also { graph ->
    graph.koin.loadModules(
        listOf(
            module {
                single<DeviceModels> { models }
                single<DeviceTranslator> { translator }
            },
        ),
    )
    pairs.forEach(models::arrive)
    graph.chooseFor(DEVICE_PROVIDER, field, automatic)
}

private suspend fun TestScope.readerGraph(http: HttpClient): TestGraph = testGraph(http, dispatcher = UnconfinedTestDispatcher(testScheduler), clock = { 1_000 }).also {
    it.prefs.set(AiEnabledPref, true)
    it.prefs.set(KeptLanguagesPref, "pt")
    it.prefs.set(OtherLanguagesPref, "pt-BR")
}

private suspend fun TestGraph.chooseFor(provider: String, field: TranslatedField, automatic: Boolean) = get<TranslationProviders>().run {
    choose(null)
    choose(provider, listOf(field), automatic)
}

/** [text] with " pt" after it, or each text of the list it holds. */
internal fun inPortuguese(text: String): String = if (text.startsWith("[")) Json.encodeToString(Json.decodeFromString<List<String>>(text).map { "$it pt" }) else "$text pt"
