package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val MODEL = 7L
private const val FIRST_SESSION = 70L
private const val GROUP = "en-es-it-pt"
private val sound = floatArrayOf(0.5f, -0.5f)

class TinyAsrAdapterTest {
    private val threads = TestThreads()
    private val directory = tempDirectory("speech-models")

    @AfterTest
    fun closeThreads() = threads.close()

    /** Records each call; [onLoad], [onOpen] and [onHear] answer them. Its text is how many samples it heard. */
    private class Library(
        override val available: Boolean = true,
        private val onLoad: (failed: (String) -> Unit) -> Long = { MODEL },
        private val onOpen: (failed: (String) -> Unit) -> Long? = { null },
        private val onHear: () -> Boolean = { true },
    ) : TinyAsrLibrary {
        val calls = copyOnWriteList<String>()
        private var opened = FIRST_SESSION
        private var heard = 0

        override fun load(speech: String, activity: String, failed: (String) -> Unit): Long {
            calls += "load $speech $activity"
            return onLoad(failed)
        }

        override fun open(model: Long, language: String, failed: (String) -> Unit): Long {
            calls += "$model open $language"
            return onOpen(failed) ?: opened++
        }

        override fun hear(session: Long, samples: FloatArray): Boolean {
            calls += "$session hear ${samples.size}"
            heard += samples.size
            return onHear().also { calls += "$session heard" }
        }

        override fun finish(session: Long): Boolean {
            calls += "$session finish"
            return true
        }

        override fun text(session: Long, committed: Boolean): String = if (committed) "$heard samples" else " and more"

        override fun close(session: Long) {
            calls += "$session close"
        }

        override fun free(model: Long) {
            calls += "$model free"
        }
    }

    private val files = listOf("$GROUP.tzf", "silero_vad.onnx")

    private fun putFiles() = files.forEach { systemFileSystem().writeText(directory / it, "") }

    private suspend fun load(library: TinyAsrLibrary, dispatcher: CoroutineDispatcher): SpeechModel {
        putFiles()
        return TinyAsrAdapter(library, dispatcher).load(directory, GROUP)
    }

    private suspend fun TestScope.load(library: TinyAsrLibrary) = load(library, StandardTestDispatcher(testScheduler))

    /** The calls after the load, the first one. */
    private fun Library.sinceLoad() = calls.drop(1)

    @Test fun `a load gives the library the model of the group and the voice detector`() = runTest {
        val library = Library()

        load(library)

        assertEquals(listOf("load ${files.joinToString(" ") { (directory / it).toString() }}"), library.calls.toList())
    }

    @Test fun `a device without the library says so`() = runTest {
        val library = Library(available = false)

        assertFalse(TinyAsrAdapter(library).available)
        assertFailsWith<SpeechException> { load(library) }
        assertEquals(emptyList(), library.calls.toList())
    }

    @Test fun `a missing file is named`() = runTest {
        val library = Library()
        putFiles()
        systemFileSystem().delete(directory / "silero_vad.onnx")

        val e = assertFailsWith<SpeechException> { TinyAsrAdapter(library, StandardTestDispatcher(testScheduler)).load(directory, GROUP) }

        assertEquals("The model file silero_vad.onnx is missing", e.message)
        assertEquals(emptyList(), library.calls.toList())
    }

    @Test fun `a refused model and a refused language say why`() = runTest {
        val refuse = { failed: (String) -> Unit ->
            failed("no good")
            0L
        }

        assertEquals("no good", assertFailsWith<SpeechException> { load(Library(onLoad = refuse)) }.message)
        val library = Library(onOpen = refuse)
        assertEquals("no good", assertFailsWith<SpeechException> { load(library).listen("ja") }.message)
        assertEquals(listOf("7 open ja"), library.sinceLoad())
    }

    @Test fun `a tag becomes the code of the models`() {
        val codes = mapOf(
            "pt-BR" to "pt",
            "EN_us" to "en",
            "zh-CN" to "zh",
            "zh-Hant-HK" to "zh-Hant",
            "zh_TW" to "zh-Hant",
            "sr-Latn-RS" to "sr-Latn",
            "ar-EG" to "ar-EG",
            "ar-SA" to "ar",
            "ar-LB" to "ar-Levantine",
            "ar-AE" to "ar-Gulf",
            "nb-NO" to "no-Bokmål",
            "ckb-IQ" to "ku-Sorani",
            "iw" to "he",
        )
        assertEquals(codes, codes.mapValues { (tag, _) -> recognizedLanguage(tag) })
    }

    @Test fun `a session hears each piece and gives the text so far`() = runTest {
        val library = Library()
        val session = load(library).listen("pt-BR")

        assertEquals(SpeechText("2 samples", " and more"), session.hear(sound))
        assertEquals(SpeechText("4 samples", " and more"), session.hear(sound))
        assertEquals(SpeechText("4 samples", " and more"), session.hear(floatArrayOf()))
        assertEquals(SpeechText("4 samples", " and more"), session.finish())

        assertEquals(listOf("7 open pt", "70 hear 2", "70 heard", "70 hear 2", "70 heard", "70 finish"), library.sinceLoad())
    }

    @Test fun `a session that failed says so and still closes`() = runTest {
        val library = Library(onHear = { false })
        val session = load(library).listen("pt")

        assertFailsWith<SpeechException> { session.hear(sound) }
        session.close()

        assertEquals("70 close", library.calls.last())
    }

    @Test fun `a closed session is freed once and hears no more`() = runTest {
        val library = Library()
        val model = load(library)
        val session = model.listen("pt")
        val other = model.listen("en")

        session.close()
        session.close()

        assertFailsWith<SpeechException> { session.hear(sound) }
        assertFailsWith<SpeechException> { session.finish() }
        other.hear(sound)
        assertEquals(listOf("7 open pt", "7 open en", "70 close", "71 hear 2", "71 heard"), library.sinceLoad())
    }

    @Test fun `a closed model frees its sessions first and listens no more`() = runTest {
        val library = Library()
        val model = load(library)
        val session = model.listen("pt")
        model.listen("en").close()

        model.close()
        model.close()
        session.close()

        assertFailsWith<SpeechException> { session.hear(sound) }
        assertFailsWith<SpeechException> { model.listen("pt") }
        assertEquals(listOf("7 open pt", "7 open en", "71 close", "70 close", "7 free"), library.sinceLoad())
    }

    /** A library whose [Library.hear] tells [entered] and waits for [leave]. */
    private class Slow {
        val entered = CompletableDeferred<Unit>()
        val leave = CompletableDeferred<Unit>()

        fun <T> answer(answer: T): T {
            entered.complete(Unit)
            runBlocking { leave.await() }
            return answer
        }
    }

    @Test fun `a close waits for the piece being heard`() = runBlocking {
        val slow = Slow()
        val library = Library(onHear = { slow.answer(true) })
        val model = load(library, threads.dispatcher)
        val session = model.listen("pt")
        val heard = async { session.hear(sound) }
        slow.entered.await()

        val closed = launch { model.close() }
        slow.leave.complete(Unit)
        closed.join()

        assertEquals("2 samples", heard.await().committed)
        assertEquals(listOf("7 open pt", "70 hear 2", "70 heard", "70 close", "7 free"), library.sinceLoad())
    }

    @Test fun `a cancelled session still closes`() = runBlocking {
        val slow = Slow()
        val library = Library(onHear = { slow.answer(true) })
        val work = launch {
            val model = load(library, threads.dispatcher)
            try {
                val session = model.listen("pt")
                repeat(2) { session.hear(sound) }
            } finally {
                model.close()
            }
        }
        slow.entered.await()

        work.cancel()
        slow.leave.complete(Unit)
        work.join()

        assertEquals(listOf("7 open pt", "70 hear 2", "70 heard", "70 close", "7 free"), library.sinceLoad())
    }

    @Test fun `a load cancelled meanwhile frees its model`() = runBlocking {
        val slow = Slow()
        val library = Library(onLoad = { slow.answer(MODEL) })
        val load = launch { load(library, threads.dispatcher) }
        slow.entered.await()

        load.cancel()
        slow.leave.complete(Unit)
        load.join()

        assertTrue(load.isCancelled)
        assertEquals(listOf("7 free"), library.sinceLoad())
    }
}
