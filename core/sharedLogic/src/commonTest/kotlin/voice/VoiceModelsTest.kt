package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.exists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Buffer
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val OWN = "own.test"
private const val UPSTREAM = "upstream.test"
private const val VAD = "silero_vad.onnx.gz"

private val romance = VoiceModel("es-pt", setOf("es", "pt"))
private val japanese = VoiceModel("ja", setOf("ja"))

/** The store over two models of small files, and a server for each of the two addresses. What it shares with translation is in `DeviceModelsTest`. */
class VoiceModelsTest {
    private val threads = TestThreads()
    private val plain = listOf("es-pt.tzf", "ja.tzf", "silero_vad.onnx").associateWith { Random(it.hashCode()).nextBytes(20_000) }
    private val packed = plain.entries.associate { (name, bytes) -> "$name.gz" to gzipBytes(bytes) }
    private val root = tempDirectory("voice") / "voice-models"
    private val device = DeviceState()

    /** Every request: host and file. */
    private val asked = copyOnWriteList<Pair<String, String>>()

    /** What the app's own copy has of a file; null when it is not there. */
    private var own: suspend (name: String) -> ByteArray? = { packed.getValue(it) }

    private val http = HttpClient(
        MockEngine { request ->
            val name = request.url.segments.last()
            asked += request.url.host to name
            val bytes = if (request.url.host == OWN) own(name) else packed.getValue(name)
            if (bytes == null) respond("", HttpStatusCode.NotFound) else respond(bytes, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, "${bytes.size}"))
        },
    )

    private fun store() = StoredVoiceModels(
        http = http,
        device = device,
        root = root,
        scope = threads.scope(),
        ioDispatcher = threads.dispatcher,
        manifest = packed.map { (name, bytes) -> ModelFile(name, bytes.size.toLong(), sha256Of(bytes).toHexString()) },
        addresses = { listOf("https://$OWN/${it.name}", "https://$UPSTREAM/${it.name}") },
    )

    @AfterTest fun closeThreads() = threads.close()

    private fun run(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(20_000) { threads.run(block) } }

    private suspend fun StoredVoiceModels.end(model: VoiceModel): ModelDownload? = downloads.first { it[model] !is ModelDownload.Running }[model]

    private suspend fun StoredVoiceModels.fetched(model: VoiceModel): StoredVoiceModels = apply {
        download(model)
        assertNull(end(model))
    }

    /** The files in the folder of the store, at any depth. */
    private fun onDisk(): Set<String> = root.children().flatMap { folder -> folder.children().map { it.name } }.toSet()

    @Test fun aDownloadLeavesTheUnpackedModelAndTheVoiceDetector() = run {
        val store = store()
        assertEquals(listOf(romance, japanese), store.models)
        assertNull(store.paths(romance))
        store.fetched(romance)
        val paths = assertNotNull(store.paths(romance))
        assertContentEquals(plain["es-pt.tzf"], paths.speech.readBytes())
        assertContentEquals(plain["silero_vad.onnx"], paths.activity.readBytes())
        assertEquals(setOf("es-pt.tzf", "silero_vad.onnx"), onDisk())
        assertNull(store.paths(japanese))
        assertEquals(listOf(OWN to "es-pt.tzf.gz", OWN to VAD), asked.toList())
    }

    @Test fun aSecondModelFetchesOnlyItsOwnFile() = run {
        val store = store().fetched(romance)
        asked.clear()
        store.fetched(japanese)
        assertEquals(listOf(OWN to "ja.tzf.gz"), asked.toList())
        assertNotNull(store.paths(japanese))
    }

    @Test fun theAuthorsFileIsTakenWhenOursIsMissingOrDoesNotMatch() = run {
        own = { name -> if (name == VAD) null else ByteArray(packed.getValue(name).size) }
        val store = store().fetched(romance)
        assertEquals(listOf(OWN to "es-pt.tzf.gz", UPSTREAM to "es-pt.tzf.gz", OWN to VAD, UPSTREAM to VAD), asked.toList())
        assertContentEquals(plain["es-pt.tzf"], assertNotNull(store.paths(romance)).speech.readBytes())
    }

    @Test fun aMeteredConnectionIsAskedAboutFirst() = run {
        device.metered.value = true
        val store = store()
        store.download(romance)
        assertEquals(ModelDownload.Failed(ModelProblem.METERED), store.end(romance))
        assertTrue(asked.isEmpty())
        store.download(romance, overMetered = true)
        assertNull(store.end(romance))
        assertNotNull(store.paths(romance))
    }

    @Test fun aCancelledDownloadIsForgotten() = run {
        val never = CompletableDeferred<ByteArray?>()
        own = { never.await() }
        val store = store()
        store.download(romance)
        store.cancel(romance)
        assertEquals(emptyMap(), store.downloads.value)
        own = { packed.getValue(it) }
        store.fetched(romance)
        assertNotNull(store.paths(romance))
    }

    @Test fun pickedFilesMakeAModelReady() = run {
        val store = store()
        for (name in listOf("ja.tzf.gz", VAD)) assertEquals(name, assertIs<ModelImport.Done>(store.import(Buffer().write(packed.getValue(name)))).file.name)
        assertNotNull(store.paths(japanese))
        assertEquals(ModelImport.Failed(ModelProblem.MISMATCH), store.import(Buffer().write(plain.getValue("ja.tzf"))))
        assertTrue(asked.isEmpty())
    }

    @Test fun theVoiceDetectorGoesWithTheLastModel() = run {
        val store = store().fetched(romance).fetched(japanese)
        store.remove(romance)
        assertEquals(setOf("ja.tzf.gz", VAD), store.installed.value.keys)
        assertNotNull(store.paths(japanese))
        store.remove(japanese)
        assertEquals(emptyMap(), store.installed.value)
        assertEquals(emptySet(), onDisk())
    }

    @Test fun everythingGoesAtOnce() = run {
        val store = store().fetched(romance).fetched(japanese)
        store.removeAll()
        assertEquals(emptyMap(), store.installed.value)
        assertTrue(!root.exists())
    }

    @Test fun theModelIsThereTheNextTimeTheAppStarts() = run {
        store().fetched(romance)
        assertNotNull(store().paths(romance))
    }
}
