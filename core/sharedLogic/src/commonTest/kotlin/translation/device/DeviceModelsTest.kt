package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha256Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.devicemodels.ModelProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.exists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.mkdirs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Buffer
import okio.IOException
import okio.Source
import okio.Timeout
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
private const val HALF = 20_000

private val enPt = ModelPair("en", "pt")
private val esPt = ModelPair("es", "pt")

private typealias Answer = suspend MockRequestHandleScope.(name: String, from: Int) -> HttpResponseData

/** The store over three languages of small files, and a server for each of the two addresses. */
class DeviceModelsTest {
    private val threads = TestThreads()
    private val plain = (listOf("core") + listOf("en", "es", "pt").flatMap { listOf(it, "${it}_in", "${it}_out") })
        .associateWith { Random(it.hashCode()).nextBytes(2 * HALF) }
    private val packed = plain.entries.associate { (name, bytes) -> "$name.ttpack.gz" to gzipBytes(bytes) }
    private val files = packed.map { (name, bytes) -> ModelFile(name, bytes.size.toLong(), sha256Of(bytes).toHexString()) }
    private val root = tempDirectory("models") / "translation-models"
    private val device = DeviceState()

    /** Every request: host, file and the byte it starts from. */
    private val asked = copyOnWriteList<Triple<String, String, Int>>()
    private var own: Answer = { name, from -> whole(name, from) }
    private var upstream: Answer = { name, from -> whole(name, from) }
    private val keptFromBackup = copyOnWriteList<List<String>>()

    private val http = HttpClient(
        MockEngine { request ->
            val name = request.url.segments.last()
            val from = request.headers[HttpHeaders.Range]?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
            asked += Triple(request.url.host, name, from)
            (if (request.url.host == OWN) own else upstream)(name, from)
        },
    )

    private fun store(release: String = "models-1") = StoredDeviceModels(
        http = http,
        device = device,
        root = root,
        scope = threads.scope(),
        ioDispatcher = threads.dispatcher,
        manifest = files,
        release = release,
        addresses = { listOf("https://$OWN/${it.name}", "https://$UPSTREAM/${it.name}") },
        keepOutOfBackup = { folder -> keptFromBackup += folder.children().map { it.name } },
    )

    @AfterTest fun closeThreads() = threads.close()

    private fun run(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(20_000) { threads.run(block) } }

    private fun MockRequestHandleScope.whole(name: String, from: Int, bytes: ByteArray = packed.getValue(name)): HttpResponseData {
        val length = HttpHeaders.ContentLength to listOf("${bytes.size - from}")
        return if (from == 0) {
            respond(bytes, HttpStatusCode.OK, headersOf(length))
        } else {
            respond(bytes.copyOfRange(from, bytes.size), HttpStatusCode.PartialContent, headersOf(length, HttpHeaders.ContentRange to listOf("bytes $from-${bytes.size - 1}/${bytes.size}")))
        }
    }

    /** The first [HALF] bytes of [name], then whatever [rest] does. */
    private fun MockRequestHandleScope.half(name: String, rest: suspend () -> Unit): HttpResponseData {
        val bytes = packed.getValue(name)
        val body = threads.scope().writer {
            channel.writeFully(bytes, 0, HALF)
            channel.flush()
            rest()
        }.channel
        return respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentLength, "${bytes.size}"))
    }

    private fun MockRequestHandleScope.missing(): HttpResponseData = respond("", HttpStatusCode.NotFound)

    private suspend fun StoredDeviceModels.end(pair: ModelPair): ModelDownload? = downloads.first { it[pair] !is ModelDownload.Running }[pair]

    /** Waits until half of a file has arrived, after the whole of [before]. */
    private suspend fun StoredDeviceModels.halfWay(pair: ModelPair, before: String? = null) {
        val whole = before?.let { packed.getValue(it).size } ?: 0
        downloads.first { ((it[pair] as? ModelDownload.Running)?.doneBytes ?: 0) >= whole + HALF }
    }

    private suspend fun StoredDeviceModels.fetched(pair: ModelPair): StoredDeviceModels = apply {
        download(pair)
        assertNull(end(pair))
    }

    private fun names(vararg parts: String) = parts.map { "$it.ttpack.gz" }.toSet()

    /** The files in the folder of the store, at any depth. */
    private fun onDisk(): Set<String> = root.children().flatMap { folder -> folder.children().map { it.name } }.toSet()

    private fun problem(download: ModelDownload?): ModelProblem = assertIs<ModelDownload.Failed>(download).problem

    @Test fun aDownloadLeavesTheUnpackedFilesOfThePair() = run {
        val store = store().fetched(enPt)
        assertEquals(names("core", "en", "en_in", "pt", "pt_out"), store.installed.value.keys)
        assertEquals(2L * HALF, store.installed.value["core.ttpack.gz"])
        val paths = assertNotNull(store.paths(enPt))
        assertContentEquals(plain["core"], paths.core.readBytes())
        assertContentEquals(plain["en"], paths.source.readBytes())
        assertContentEquals(plain["en_in"], paths.input.readBytes())
        assertContentEquals(plain["pt"], paths.target.readBytes())
        assertContentEquals(plain["pt_out"], paths.output.readBytes())
        assertEquals(setOf("core.ttpack", "en.ttpack", "en_in.ttpack", "pt.ttpack", "pt_out.ttpack"), onDisk())
        assertTrue(asked.all { it.first == OWN })
    }

    @Test fun aPairIsNotReadyWhileAFileIsMissing() = run {
        val store = store().fetched(enPt)
        assertNull(store.paths(ModelPair("pt", "en")))
        assertNull(store.paths(esPt))
    }

    @Test fun whatIsOnTheDeviceIsNotFetchedAgain() = run {
        val store = store().fetched(enPt)
        asked.clear()
        store.fetched(esPt)
        assertEquals(listOf("es.ttpack.gz", "es_in.ttpack.gz"), asked.map { it.second })
        store.fetched(esPt)
        assertEquals(2, asked.size)
    }

    @Test fun theProgressCountsTheFilesThatWereMissing() = run {
        val store = store().fetched(enPt)
        own = { name, _ -> half(name) { awaitCancellation() } }
        store.download(esPt)
        store.halfWay(esPt)
        val running = assertIs<ModelDownload.Running>(store.downloads.value[esPt])
        assertEquals(files.filter { it.name in names("es", "es_in") }.sumOf { it.bytes }, running.totalBytes)
        assertEquals(HALF.toLong(), running.doneBytes)
    }

    @Test fun theAuthorsFileIsTakenWhenOursIsNotThere() = run {
        own = { _, _ -> missing() }
        store().fetched(enPt)
        assertEquals(listOf(OWN, UPSTREAM), asked.take(2).map { it.first })
    }

    @Test fun theAuthorsFileIsTakenWhenOursDoesNotMatch() = run {
        own = { name, from -> whole(name, from, ByteArray(packed.getValue(name).size)) }
        val store = store().fetched(enPt)
        assertContentEquals(plain["core"], assertNotNull(store.paths(enPt)).core.readBytes())
        assertEquals(Triple(UPSTREAM, "core.ttpack.gz", 0), asked[1])
    }

    @Test fun aFileThatNeverMatchesIsDeleted() = run {
        val other: Answer = { name, from -> whole(name, from, if (name == "en_in.ttpack.gz") ByteArray(packed.getValue(name).size) else packed.getValue(name)) }
        own = other
        upstream = other
        val store = store()
        store.download(enPt)
        assertEquals(ModelProblem.MISMATCH, problem(store.end(enPt)))
        assertEquals(setOf("core.ttpack", "en.ttpack"), onDisk())
        assertEquals(names("core", "en"), store.installed.value.keys)
    }

    @Test fun aFileOfAnotherSizeIsNotReadToItsEnd() = run {
        val endless: Answer = { name, _ -> respond(threads.scope().writer { while (true) channel.writeFully(packed.getValue(name)) }.channel) }
        own = { name, from -> whole(name, from, ByteArray(packed.getValue(name).size + 1)) }
        upstream = endless
        val store = store()
        store.download(enPt)
        assertEquals(ModelProblem.MISMATCH, problem(store.end(enPt)))
        assertEquals(emptySet(), onDisk())
    }

    @Test fun aMismatchIsNamedAlsoWhenTheOtherAddressDoesNotAnswer() = run {
        own = { name, from -> whole(name, from, ByteArray(packed.getValue(name).size)) }
        upstream = { _, _ -> missing() }
        val store = store()
        store.download(enPt)
        assertEquals(ModelProblem.MISMATCH, problem(store.end(enPt)))
    }

    @Test fun aDownloadThatStoppedGoesOnFromTheSameByte() = run {
        val breaks = CompletableDeferred<Unit>()
        own = { name, _ ->
            half(name) {
                breaks.await()
                throw IOException("the connection broke")
            }
        }
        upstream = { _, _ -> missing() }
        val store = store()
        store.download(enPt)
        store.halfWay(enPt)
        breaks.complete(Unit)
        assertEquals(ModelProblem.STOPPED, problem(store.end(enPt)))
        assertEquals(emptyMap(), store.installed.value)
        own = { name, from -> whole(name, from) }
        asked.clear()
        store.fetched(enPt)
        assertEquals(Triple(OWN, "core.ttpack.gz", HALF), asked.first())
    }

    @Test fun aCancelledDownloadLeavesOnlyWholeFiles() = run {
        own = { name, from -> if (name == "core.ttpack.gz") whole(name, from) else half(name) { awaitCancellation() } }
        val store = store()
        store.download(enPt)
        store.halfWay(enPt, before = "core.ttpack.gz")
        store.cancel(enPt)
        assertNull(store.downloads.value[enPt])
        own = { name, from -> whole(name, from) }
        asked.clear()
        store.fetched(enPt)
        assertEquals(Triple(OWN, "en.ttpack.gz", 0), asked.first())
    }

    @Test fun cancellingWhatFailedDeletesWhatArrivedOfTheFile() = run {
        own = { name, _ -> half(name) { awaitCancellation() } }
        val store = store()
        store.cancel(enPt)
        store.download(enPt)
        store.halfWay(enPt)
        device.metered.value = true
        store.end(enPt)
        assertEquals(setOf("core.ttpack.gz.part", "core.ttpack.gz.part.total"), onDisk())
        store.cancel(enPt)
        assertEquals(emptyMap(), store.downloads.value)
        while (onDisk().isNotEmpty()) delay(10)
    }

    @Test fun aRetryCancelledWhileItWaitsDeletesWhatArrivedBefore() = run {
        own = { name, from -> if (name == "core.ttpack.gz") whole(name, from) else half(name) { awaitCancellation() } }
        val store = store()
        store.download(enPt)
        store.halfWay(enPt, before = "core.ttpack.gz")
        device.metered.value = true
        store.end(enPt)
        assertTrue("en.ttpack.gz.part" in onDisk())
        device.metered.value = false
        store.download(esPt)
        store.halfWay(esPt)
        store.download(enPt)
        store.cancel(enPt)
        store.cancel(esPt)
        while (onDisk() != setOf("core.ttpack")) delay(10)
    }

    @Test fun cancellingAPairKeepsWhatAnotherOneGoesOnFrom() = run {
        own = { name, _ -> half(name) { awaitCancellation() } }
        val store = store()
        store.download(enPt)
        store.halfWay(enPt)
        device.metered.value = true
        store.end(enPt)
        store.download(esPt)
        store.end(esPt)
        store.cancel(esPt)
        device.metered.value = false
        own = { name, from -> whole(name, from) }
        asked.clear()
        store.fetched(enPt)
        assertEquals(Triple(OWN, "core.ttpack.gz", HALF), asked.first())
    }

    @Test fun aMeteredConnectionIsAskedAboutFirst() = run {
        device.metered.value = true
        val store = store()
        store.download(enPt)
        assertEquals(ModelProblem.METERED, problem(store.end(enPt)))
        assertTrue(asked.isEmpty())
        store.download(enPt, overMetered = true)
        assertNull(store.end(enPt))
        assertNotNull(store.paths(enPt))
    }

    @Test fun aConnectionThatBecomesMeteredStopsTheDownload() = run {
        own = { name, _ -> half(name) { awaitCancellation() } }
        val store = store()
        store.download(enPt)
        store.halfWay(enPt)
        device.metered.value = true
        assertEquals(ModelProblem.METERED, problem(store.end(enPt)))
        assertEquals(1, asked.size)
        device.metered.value = false
        own = { name, from -> whole(name, from) }
        store.fetched(enPt)
        assertEquals(Triple(OWN, "core.ttpack.gz", HALF), asked[1])
    }

    @Test fun twoPairsFetchTheFilesTheyShareOnce() = run {
        val goOn = CompletableDeferred<Unit>()
        own = { name, from ->
            goOn.await()
            whole(name, from)
        }
        val store = store()
        store.download(enPt)
        store.download(enPt)
        store.download(esPt)
        assertEquals(setOf(enPt, esPt), store.downloads.value.keys)
        goOn.complete(Unit)
        assertNull(store.end(enPt))
        assertNull(store.end(esPt))
        assertEquals(names("core", "en", "en_in", "es", "es_in", "pt", "pt_out"), asked.map { it.second }.toSet())
        assertEquals(7, asked.size)
    }

    @Test fun aFolderThatCannotBeMadeIsAProblemOfTheStorage() = run {
        root.writeBytes(ByteArray(1))
        val store = store()
        store.download(enPt)
        assertEquals(ModelProblem.STORAGE, problem(store.end(enPt)))
        assertTrue(asked.isEmpty())
    }

    @Test fun aPickedFileIsKnownByItsContent() = run {
        val store = store()
        for (name in listOf("core", "en", "en_in", "pt", "pt_out")) {
            val imported = assertIs<ModelImport.Done>(store.import(Buffer().write(packed.getValue("$name.ttpack.gz"))))
            assertEquals("$name.ttpack.gz", imported.file.name)
        }
        assertContentEquals(plain["pt_out"], assertNotNull(store.paths(enPt)).output.readBytes())
        assertEquals(5, onDisk().size)
        assertTrue(asked.isEmpty())
    }

    @Test fun aPickedFileThatCompletesAPairForgetsItsFailure() = run {
        val allButOne: Answer = { name, from -> if (name == "pt_out.ttpack.gz") missing() else whole(name, from) }
        own = allButOne
        upstream = allButOne
        val store = store()
        store.download(enPt)
        assertEquals(ModelProblem.STOPPED, problem(store.end(enPt)))
        assertIs<ModelImport.Done>(store.import(Buffer().write(packed.getValue("pt_out.ttpack.gz"))))
        assertNotNull(store.paths(enPt))
        assertEquals(emptyMap(), store.downloads.value)
    }

    @Test fun aPickedFileThatIsNoModelIsRefused() = run {
        val store = store()
        val endless = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long = byteCount.also { sink.write(ByteArray(it.toInt())) }
            override fun timeout() = Timeout.NONE
            override fun close() = Unit
        }
        for (picked in listOf(Buffer().write(ByteArray(HALF)), Buffer().write(plain.getValue("core")), Buffer(), endless)) {
            assertEquals(ModelImport.Failed(ModelProblem.MISMATCH), store.import(picked))
        }
        assertEquals(emptySet(), onDisk())
        assertEquals(emptyMap(), store.installed.value)
    }

    @Test fun aPickedFileThatCannotBeReadLeavesNothing() = run {
        val broken = object : Source {
            private var read = false
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (read) throw IOException("gone")
                read = true
                return 10L.also { sink.write(ByteArray(10)) }
            }
            override fun timeout() = Timeout.NONE
            override fun close() = Unit
        }
        assertEquals(ModelImport.Failed(ModelProblem.STOPPED), store().import(broken))
        assertEquals(emptySet(), onDisk())
    }

    @Test fun aLanguageGoesWithItsFilesAndTheLastOneWithTheCore() = run {
        val store = store().fetched(enPt).fetched(esPt)
        store.remove("en")
        assertEquals(names("core", "es", "es_in", "pt", "pt_out"), store.installed.value.keys)
        assertNotNull(store.paths(esPt))
        store.remove("es")
        assertEquals(names("core", "pt", "pt_out"), store.installed.value.keys)
        store.remove("pt")
        assertEquals(emptyMap(), store.installed.value)
        assertEquals(emptySet(), onDisk())
    }

    @Test fun removingALanguageEndsItsDownload() = run {
        own = { name, _ -> half(name) { awaitCancellation() } }
        val store = store()
        store.download(enPt)
        store.halfWay(enPt)
        store.remove("pt")
        assertEquals(emptyMap(), store.downloads.value)
        assertEquals(emptySet(), onDisk())
    }

    @Test fun everythingGoesAtOnce() = run {
        val store = store().fetched(enPt)
        own = { name, _ -> half(name) { awaitCancellation() } }
        store.download(esPt)
        store.halfWay(esPt)
        store.removeAll()
        assertEquals(emptyMap(), store.installed.value)
        assertEquals(emptyMap(), store.downloads.value)
        assertTrue(!root.exists())
        own = { name, from -> whole(name, from) }
        store.fetched(enPt)
        assertNotNull(store.paths(enPt))
    }

    @Test fun theFilesAreThereTheNextTimeTheAppStarts() = run {
        store().fetched(enPt)
        val next = store()
        assertEquals(names("core", "en", "en_in", "pt", "pt_out"), next.installed.value.keys)
        assertNotNull(next.paths(enPt))
    }

    @Test fun theFilesOfAnotherReleaseAndWhatWasLeftHalfUnpackedAreDeleted() = run {
        store().fetched(enPt)
        (root / "models-2").mkdirs()
        val left = (root / "models-2" / "core.ttpack.1.tmp").also { it.writeBytes(ByteArray(1)) }
        val next = store("models-2")
        assertEquals(emptyMap(), next.installed.value)
        next.fetched(enPt)
        assertTrue(!left.exists())
        assertEquals(listOf("models-2"), root.children().map { it.name })
    }

    @Test fun theFolderIsKeptOutOfTheBackupBeforeAnyFileIsInIt() = run {
        store().fetched(enPt)
        assertEquals(emptyList(), keptFromBackup.first())
    }
}
