package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkClaim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkResolution
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LinkResolver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.LinkResolver
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ApiV36Test {
    private suspend fun rt(code: String) = ExtensionRuntime.load(VerifiedExtension(manifest(), code), { error("no http") }, MemoryStore())

    @Test fun minApi() {
        requireLoadable(manifest())
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "3.0.0")) }
    }

    @Test fun resolveHandleReturnsTargetOrNullWithoutMinApiBump() = runTest {
        val code = """globalThis.extension = { async resolveHandle(h) { return h === "@alice" ? { kind: "creator", id: "UC1" } : null; } };"""
        rt(code).use {
            assertEquals(UrlTarget(UrlKind.CREATOR, "UC1"), it.resolveHandle("@alice"))
            assertNull(it.resolveHandle("@nobody"))
        }
        rt("globalThis.extension = {};").use {
            assertNull(it.resolveHandle("@alice"))
        }
    }

    @Test fun linkResolverResolvesHandleAgainstContextSourceOnly() = runTest {
        val lib = testGraph()
        val code = """globalThis.extension = { async resolveHandle(h) { return h === "@alice" ? { kind: "creator", id: "UC1" } : null; } };"""
        val mb = """{"id":"a.ext","name":"A","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["a.test"],"capabilities":["creator"]}"""
        lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("a.test"))
        val resolver = LinkResolver(lib)
        assertEquals(LinkResolution.Claimed(LinkClaim("a.ext", null, UrlTarget(UrlKind.CREATOR, "UC1"))), resolver.resolveHandle("@alice", LinkContext("a.ext")))
        assertEquals(LinkResolution.Unclaimed, resolver.resolveHandle("@nobody", LinkContext("a.ext")))
        assertEquals(LinkResolution.Unclaimed, resolver.resolveHandle("@alice", LinkContext("other.ext")))
        assertEquals(LinkResolution.Unclaimed, resolver.resolveHandle("@alice", LinkContext(null)))
    }
}
