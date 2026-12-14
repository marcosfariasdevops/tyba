package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val BUNDLE = """globalThis.extension = { async uploads(id) { if (id === "bad") throw new Error("boom"); return { items: [] }; } };"""
private const val REPO = "https://repo.test/index.json"

class CallTest {
    private suspend fun library(signedOk: Boolean = true): Library {
        val keys = Keys()
        val l = testLibrary()
        l.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(Manifest("c.ext", "c.ext", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL))
        val signed = if (signedOk) BUNDLE else "// other"
        l.db.extensions().upsertInstalled(InstalledExtension("c.ext", REPO, "c.ext", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), signed.encodeToByteArray())))
        return l
    }

    private suspend fun outcomes(l: Library, source: String, items: List<String>, each: suspend (ExtensionRuntime, String) -> Unit = { rt, id -> rt.uploads(id) }): List<CallOutcome> {
        val out = mutableListOf<CallOutcome>()
        l.sourceCalls.forEachOfSource(source, items, { _, o -> out += o }, each)
        return out
    }

    @Test fun callSourceMissingIsNotInstalled() = runBlocking<Unit> {
        val e = assertFailsWith<ExtensionRejected> { library().sourceCalls.callSource("nope") { } }
        assertEquals("extension not installed: nope", e.message)
    }

    @Test fun callSourceOrNullMissingIsNull() = runBlocking<Unit> { assertNull(library().sourceCalls.callSourceOrNull("nope") { 1 }) }

    @Test fun callSourceReturnsBlockValue() = runBlocking<Unit> { assertEquals(7, library().sourceCalls.callSource("c.ext") { 7 }) }

    @Test fun batchOutcomesInOrder() = runBlocking<Unit> {
        val o = outcomes(library(), "c.ext", listOf("a", "bad", "c"))
        assertEquals(CallOutcome.Ok, o[0])
        assertTrue((o[1] as CallOutcome.Failed).error.contains("boom"))
        assertEquals(CallOutcome.Ok, o[2])
        assertEquals(3, o.size)
    }

    @Test fun batchMissingSource() = runBlocking<Unit> {
        assertEquals(List(2) { CallOutcome.NotInstalled }, outcomes(library(), "nope", listOf("a", "b")))
    }

    @Test fun batchOpenFailure() = runBlocking<Unit> {
        val o = outcomes(library(signedOk = false), "c.ext", listOf("a", "b"))
        assertTrue(o.all { it is CallOutcome.Failed })
        assertEquals(1, o.toSet().size)
    }

    @Test fun batchCancellationPropagates() = runBlocking<Unit> {
        assertFailsWith<CancellationException> { outcomes(library(), "c.ext", listOf("a")) { _, _ -> throw CancellationException("stop") } }
    }

    @Test fun errorTextFallbacks() {
        assertEquals("x", IllegalStateException("x").errorText())
        assertEquals("IllegalStateException", IllegalStateException().errorText())
        assertEquals("boom", RuntimeException(null, IllegalStateException("boom")).errorText())
        assertEquals("IllegalStateException", IllegalStateException("null").errorText())
        assertEquals("IllegalStateException", IllegalStateException("  ").errorText())
        assertEquals("error", object : Exception() {}.errorText())
    }
}
