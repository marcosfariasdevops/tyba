package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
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
    private val loadable = """{"id":"old.ext","name":"Old","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["example.org"],"capabilities":["search","chat"]}"""

    // why: an extension installed before the API major changed remains in the database
    private suspend fun rejectedLibrary(): TestGraph = testGraph().also { l ->
        l.extensions.installUnsigned(parseUnsignedExtension(loadable.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("example.org"))
        val dao = l.db.extensions()
        dao.upsertInstalled(dao.installed("old.ext")!!.copy(manifest = loadable.replace("\"2.0.0\"", "\"1.40.0\"").replace(""","audience":"general"""", "")))
    }

    @Test fun openRuntimeThrowsOneUnloadableWithTheReason() = runBlocking<Unit> {
        val e = assertFailsWith<ExtensionUnloadable> { rejectedLibrary().extensions.openRuntime("old.ext") }
        assertEquals("old.ext", e.extensionId)
        assertTrue("update the extension" in e.reason, e.reason)
    }

    @Test fun callersReportTheRejectionInsteadOfThrowingIt() = runBlocking<Unit> {
        val l = rejectedLibrary()
        assertTrue("update the extension" in assertFailsWith<ExtensionUnloadable> { l.sourceCalls.callSource("old.ext") { it.search("q") } }.errorText())
        assertNull(l.sourceCalls.callSourceOrNull("old.ext") { it.search("q") })
        assertFalse(l.seriesRepository.browsesTags("old.ext"))
        val failed = l.extensions.chat("old.ext", "item").toList().single()
        assertTrue(failed is ChatEvent.Failed && "update the extension" in failed.reason, failed.toString())
        val outcomes = mutableListOf<CallOutcome>()
        l.sourceCalls.forEachOfSource("old.ext", listOf(1, 2), { _, o -> outcomes += o }) { _, _ -> }
        assertTrue(outcomes.size == 2 && outcomes.all { it is CallOutcome.Failed && "update the extension" in it.error }, outcomes.toString())
    }

    @Test fun updatingAnOlderExtensionKeepsExistingDomainApproval() = runBlocking<Unit> {
        val library = rejectedLibrary()
        val widened = loadable.replace("example.org", """example.org","new.example.org""")
        val update = parseUnsignedExtension(widened.encodeToByteArray(), code.encodeToByteArray())
        assertEquals(InstallResult.NeedsApproval(update.manifest, setOf("new.example.org"), hiddenBrowser = false, isUpdate = true), library.extensions.installUnsigned(update))
        assertEquals(InstallResult.Installed, library.extensions.installUnsigned(update, approved = setOf("new.example.org")))
        assertNull(library.db.extensions().installed("old.ext")!!.loadRejection())
    }

    @Test fun theInstalledRowSaysWhyItIsRejected() = runBlocking<Unit> {
        val l = rejectedLibrary()
        assertTrue(l.db.extensions().installed("old.ext")!!.loadRejection()!!.contains("update the extension"))
        val fresh = testGraph()
        fresh.extensions.installUnsigned(parseUnsignedExtension(loadable.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("example.org"))
        assertNull(fresh.db.extensions().installed("old.ext")!!.loadRejection())
    }
}
