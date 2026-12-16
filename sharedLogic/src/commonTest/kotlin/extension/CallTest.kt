package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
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

// why: a stack overflow in the script engine is an Error, not an Exception, so a test throws one of its own
private class ItemFatal : Error("fatal")

class CallTest {
    private suspend fun graph(signedOk: Boolean = true): TestGraph {
        val keys = Keys()
        val l = testGraph()
        l.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(Manifest("c.ext", "c.ext", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL))
        val signed = if (signedOk) BUNDLE else "// other"
        l.db.extensions().upsertInstalled(InstalledExtension("c.ext", REPO, "c.ext", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), signed.encodeToByteArray())))
        return l
    }

    private suspend fun outcomes(l: TestGraph, source: String, items: List<String>, each: suspend (ExtensionRuntime, String) -> Unit = { rt, id -> rt.uploads(id) }): List<CallOutcome> {
        val out = mutableListOf<CallOutcome>()
        l.sourceCalls.forEachOfSource(source, items, { _, o -> out += o }, each)
        return out
    }

    @Test fun callSourceMissingIsNotInstalled() = runBlocking<Unit> {
        val e = assertFailsWith<ExtensionRejected> { graph().sourceCalls.callSource("nope") { } }
        assertEquals("extension not installed: nope", e.message)
    }

    @Test fun callSourceOrNullMissingIsNull() = runBlocking<Unit> { assertNull(graph().sourceCalls.callSourceOrNull("nope") { 1 }) }

    @Test fun callSourceReturnsBlockValue() = runBlocking<Unit> { assertEquals(7, graph().sourceCalls.callSource("c.ext") { 7 }) }

    @Test fun batchOutcomesInOrder() = runBlocking<Unit> {
        val o = outcomes(graph(), "c.ext", listOf("a", "bad", "c"))
        assertEquals(CallOutcome.Ok, o[0])
        assertTrue((o[1] as CallOutcome.Failed).error.contains("boom"))
        assertEquals(CallOutcome.Ok, o[2])
        assertEquals(3, o.size)
    }

    @Test fun batchMissingSource() = runBlocking<Unit> {
        assertEquals(List(2) { CallOutcome.NotInstalled }, outcomes(graph(), "nope", listOf("a", "b")))
    }

    @Test fun batchOpenFailure() = runBlocking<Unit> {
        val o = outcomes(graph(signedOk = false), "c.ext", listOf("a", "b"))
        assertTrue(o.all { it is CallOutcome.Failed })
        assertEquals(1, o.toSet().size)
    }

    @Test fun batchAnErrorFromOneItemFailsThatItemOnly() = runBlocking<Unit> {
        val o = outcomes(graph(), "c.ext", listOf("a", "bad", "c")) { rt, id -> if (id == "bad") throw ItemFatal() else rt.uploads(id) }
        assertEquals(CallOutcome.Ok, o[0])
        assertTrue(o[1] is CallOutcome.Failed)
        assertEquals(CallOutcome.Ok, o[2])
    }

    @Test fun batchAStackOverflowFailsThatItemOnly() = runBlocking<Unit> {
        val o = outcomes(graph(), "c.ext", listOf("a", "bad", "c")) { rt, id -> if (id == "bad") throw StackOverflowError() else rt.uploads(id) }
        assertEquals(CallOutcome.Ok, o[0])
        assertTrue(o[1] is CallOutcome.Failed)
        assertEquals(CallOutcome.Ok, o[2])
    }

    @Test fun batchAClassThatDoesNotLinkFailsThatItemOnly() = runBlocking<Unit> {
        val o = outcomes(graph(), "c.ext", listOf("a", "bad", "c")) { rt, id -> if (id == "bad") throw NoClassDefFoundError("test") else rt.uploads(id) }
        assertEquals(CallOutcome.Ok, o[0])
        assertTrue(o[1] is CallOutcome.Failed)
        assertEquals(CallOutcome.Ok, o[2])
    }

    @Test fun batchAVmFailureLeavesAfterItsOutcomeIsReported() = runBlocking<Unit> {
        val out = mutableListOf<CallOutcome>()
        assertFailsWith<OutOfMemoryError> {
            graph().sourceCalls.forEachOfSource("c.ext", listOf("a", "bad", "c"), { _, o -> out += o }) { rt, id -> if (id == "bad") throw OutOfMemoryError("test") else rt.uploads(id) }
        }
        assertEquals(2, out.size, "the item after it is not run")
        assertEquals(CallOutcome.Ok, out[0])
        assertTrue(out[1] is CallOutcome.Failed)
    }

    @Test fun batchCancellationPropagates() = runBlocking<Unit> {
        assertFailsWith<CancellationException> { outcomes(graph(), "c.ext", listOf("a")) { _, _ -> throw CancellationException("stop") } }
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
