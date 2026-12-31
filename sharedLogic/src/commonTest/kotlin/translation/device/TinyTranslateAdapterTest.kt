package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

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

class TinyTranslateAdapterTest {
    private val threads = TestThreads()
    private val directory = tempDirectory("device-models")
    private val toPortuguese = LanguagePair("en", "pt-BR")

    @AfterTest
    fun closeThreads() = threads.close()

    /** Records each call; [onLoad] and [onTranslate] answer them. */
    private class Library(
        override val available: Boolean = true,
        private val onLoad: (failed: (String) -> Unit) -> Long = { MODEL },
        private val onTranslate: (String) -> String? = { "<$it>" },
    ) : TinyTranslateLibrary {
        val loads = copyOnWriteList<Pair<List<String>, String>>()
        val calls = copyOnWriteList<String>()

        override fun load(files: List<String>, language: String, failed: (String) -> Unit): Long {
            loads += files to language
            return onLoad(failed)
        }

        override fun translate(model: Long, text: String): String? {
            calls += "$model $text"
            return onTranslate(text).also { calls += "$model done" }
        }

        override fun free(model: Long) {
            calls += "$model free"
        }
    }

    private fun putFiles(languages: LanguagePair = toPortuguese) = modelFiles(languages).forEach { systemFileSystem().writeText(directory / it, "") }

    private fun adapter(library: TinyTranslateLibrary, dispatcher: CoroutineDispatcher) = TinyTranslateAdapter(library, dispatcher)

    private fun TestScope.adapter(library: TinyTranslateLibrary) = adapter(library, StandardTestDispatcher(testScheduler))

    @Test fun `a direction needs the shared part and two files of each language`() {
        assertEquals(listOf("core.ttpack", "en.ttpack", "en_in.ttpack", "pt.ttpack", "pt_out.ttpack"), modelFiles(LanguagePair("EN-us", "pt-BR")))
    }

    @Test fun `a load gives the library the files and the whole tag`() = runTest {
        val library = Library()
        putFiles()

        adapter(library).load(directory, toPortuguese)

        assertEquals(listOf(modelFiles(toPortuguese).map { (directory / it).toString() } to "pt-BR"), library.loads.toList())
        assertEquals(emptyList(), library.calls.toList())
    }

    @Test fun `a device without the library says so`() = runTest {
        val library = Library(available = false)
        putFiles()

        assertFalse(adapter(library).available)
        assertFailsWith<DeviceTranslationException> { adapter(library).load(directory, toPortuguese) }
        assertEquals(emptyList(), library.loads.toList())
    }

    @Test fun `a missing file is named`() = runTest {
        val library = Library()
        putFiles()
        systemFileSystem().delete(directory / "pt_out.ttpack")

        val e = assertFailsWith<DeviceTranslationException> { adapter(library).load(directory, toPortuguese) }

        assertEquals("The model file pt_out.ttpack is missing", e.message)
        assertEquals(emptyList(), library.loads.toList())
    }

    @Test fun `a refused model says why and frees nothing`() = runTest {
        val library = Library(
            onLoad = { failed ->
                failed("bad magic")
                0
            },
        )
        putFiles()

        val e = assertFailsWith<DeviceTranslationException> { adapter(library).load(directory, toPortuguese) }

        assertEquals("bad magic", e.message)
        assertEquals(emptyList(), library.calls.toList())
    }

    @Test fun `texts come back in their order and a blank one as it is`() = runTest {
        val library = Library()
        putFiles()
        val model = adapter(library).load(directory, toPortuguese)

        assertEquals(listOf("<one>", " \n", "", "<two>"), model.translate(listOf("one", " \n", "", "two")))
        assertEquals(listOf("7 one", "7 done", "7 two", "7 done"), library.calls.toList())
    }

    @Test fun `a failed translation does not tell the text`() = runTest {
        putFiles()
        val model = adapter(Library(onTranslate = { null })).load(directory, toPortuguese)

        val e = assertFailsWith<DeviceTranslationException> { model.translate(listOf("a secret")) }

        assertFalse("secret" in e.message.orEmpty())
    }

    @Test fun `a closed model is freed once and translates no more`() = runTest {
        val library = Library()
        putFiles()
        val model = adapter(library).load(directory, toPortuguese)

        model.close()
        model.close()

        assertFailsWith<DeviceTranslationException> { model.translate(listOf("one")) }
        assertEquals(listOf("7 free"), library.calls.toList())
    }

    @Test fun `a close waits for the text being translated`() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val library = Library(
            onTranslate = {
                entered.complete(Unit)
                runBlocking { finish.await() }
                it
            },
        )
        putFiles()
        val model = adapter(library, threads.dispatcher).load(directory, toPortuguese)
        val translated = async { model.translate(listOf("one")) }
        entered.await()

        val closed = launch { model.close() }
        finish.complete(Unit)
        closed.join()

        assertEquals(listOf("one"), translated.await())
        assertEquals(listOf("7 one", "7 done", "7 free"), library.calls.toList())
    }

    @Test fun `a cancelled translation stops after its text and the model still closes`() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val library = Library(
            onTranslate = {
                entered.complete(Unit)
                runBlocking { finish.await() }
                it
            },
        )
        putFiles()
        val work = launch {
            val model = adapter(library, threads.dispatcher).load(directory, toPortuguese)
            try {
                model.translate(listOf("one", "two"))
            } finally {
                model.close()
            }
        }
        entered.await()

        work.cancel()
        finish.complete(Unit)
        work.join()

        assertEquals(listOf("7 one", "7 done", "7 free"), library.calls.toList())
    }

    @Test fun `a load cancelled meanwhile frees its model`() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val library = Library(
            onLoad = {
                entered.complete(Unit)
                runBlocking { finish.await() }
                MODEL
            },
        )
        putFiles()
        val load = launch { adapter(library, threads.dispatcher).load(directory, toPortuguese) }
        entered.await()

        load.cancel()
        finish.complete(Unit)
        load.join()

        assertTrue(load.isCancelled)
        assertEquals(listOf("7 free"), library.calls.toList())
    }
}
