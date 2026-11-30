package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.browsesTags
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #435: an installed extension that a newer app no longer loads fails its own calls with the reason, and never crashes a caller. */
class RejectedExtensionTest {
    private val code = """globalThis.extension = { async search(q) { return { items: [] }; } };"""
    private val loadable = """{"id":"old.ext","name":"Old","version":"1.0.0","minApi":"1.26.0","domains":["example.org"],"capabilities":["search","chat"]}"""

    // why: installed under an older app, then the app gated `languages` on 1.28.0, as with MangaDex 1.3.0
    private suspend fun rejectedLibrary(): Library = testLibrary().also { l ->
        l.installUnsigned(parseUnsignedExtension(loadable.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("example.org"))
        val dao = l.db.extensions()
        dao.upsertInstalled(dao.installed("old.ext")!!.copy(manifest = loadable.replace("\"capabilities\"", "\"languages\":[\"en\"],\"capabilities\"")))
    }

    @Test fun openRuntimeThrowsOneUnloadableWithTheReason() = runBlocking<Unit> {
        val e = assertFailsWith<ExtensionUnloadable> { rejectedLibrary().openRuntime("old.ext") }
        assertEquals("old.ext", e.extensionId)
        assertTrue("languages needs 1.28.0" in e.reason, e.reason)
    }

    @Test fun callersReportTheRejectionInsteadOfThrowingIt() = runBlocking<Unit> {
        val l = rejectedLibrary()
        assertTrue("languages needs 1.28.0" in assertFailsWith<ExtensionUnloadable> { l.callSource("old.ext") { it.search("q") } }.errorText())
        assertNull(l.callSourceOrNull("old.ext") { it.search("q") })
        assertFalse(l.browsesTags("old.ext"))
        val failed = l.chat("old.ext", "item").toList().single()
        assertTrue(failed is ChatEvent.Failed && "1.28.0" in failed.reason, failed.toString())
        val outcomes = mutableListOf<CallOutcome>()
        l.forEachOfSource("old.ext", listOf(1, 2), { _, o -> outcomes += o }) { _, _ -> }
        assertTrue(outcomes.size == 2 && outcomes.all { it is CallOutcome.Failed && "1.28.0" in it.error }, outcomes.toString())
    }

    @Test fun theInstalledRowSaysWhyItIsRejected() = runBlocking<Unit> {
        val l = rejectedLibrary()
        assertTrue(l.db.extensions().installed("old.ext")!!.loadRejection()!!.contains("languages needs 1.28.0"))
        val fresh = testLibrary()
        fresh.installUnsigned(parseUnsignedExtension(loadable.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("example.org"))
        assertNull(fresh.db.extensions().installed("old.ext")!!.loadRejection())
    }
}
