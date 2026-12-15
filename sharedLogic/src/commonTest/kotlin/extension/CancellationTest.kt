package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

// why: resolvePlaylist never settles, so a cancel always lands while the call is waiting on the extension
private const val HANGING = """globalThis.extension = { async uploads(id) { return { items: [] }; }, resolvePlaylist: () => new Promise(() => {}) };"""
private const val REPO = "https://repo.test/index.json"

private class CallFatal : Error("fatal")

class CancellationTest {
    private suspend fun graph(): TestGraph {
        val keys = Keys()
        val l = testGraph()
        l.db.extensions().insertRepos(listOf(Repo(REPO, Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(Manifest("c.ext", "c.ext", "1.0.0", "2.0.0", listOf("example.org"), setOf(Capability.CREATOR), audience = Audience.GENERAL))
        l.db.extensions().upsertInstalled(InstalledExtension("c.ext", REPO, "c.ext", "1.0.0", mb, HANGING, keys.sign(mb.encodeToByteArray(), HANGING.encodeToByteArray())))
        return l
    }

    private fun resolver(l: TestGraph, scope: CoroutineScope, dispatcher: CoroutineDispatcher = Dispatchers.Default) = LinkResolver(l.sourceCalls, l.db.extensions(), scope, dispatcher)

    @Test fun callSourceCancellationPropagates() = runBlocking<Unit> {
        assertFailsWith<CancellationException> { graph().sourceCalls.callSource("c.ext") { throw CancellationException("stop") } }
    }

    @Test fun callSourceOrNullCancellationPropagates() = runBlocking<Unit> {
        assertFailsWith<CancellationException> { graph().sourceCalls.callSourceOrNull("c.ext") { throw CancellationException("stop") } }
    }

    @Test fun callSourceErrorPropagates() = runBlocking<Unit> {
        assertFailsWith<CallFatal> { graph().sourceCalls.callSource("c.ext") { throw CallFatal() } }
    }

    @Test fun batchErrorPropagates() = runBlocking<Unit> {
        assertFailsWith<CallFatal> { graph().sourceCalls.forEachOfSource("c.ext", listOf("a"), { _, _ -> }) { _, _ -> throw CallFatal() } }
    }

    @Test fun cancelledPlaylistLookupDoesNotReturn() = runBlocking<Unit> {
        val l = graph()
        val resolver = resolver(l, this)
        val claim = LinkClaim("c.ext", null, UrlTarget(UrlKind.PLAYLIST, "p1"))
        var returned = false
        val job = launch {
            resolver.playlist(claim, "https://example.org/p")
            returned = true
        }
        delay(300)
        job.cancel()
        job.join()
        assertFalse(returned)
        assertEquals(true, job.isCancelled)
    }
}
