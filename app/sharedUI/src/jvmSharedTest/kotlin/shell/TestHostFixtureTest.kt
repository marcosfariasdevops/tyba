package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.fixtureOf
import io.gitlab.marcosfariasdev.tyba.sharedui.signManifestBundle
import io.gitlab.marcosfariasdev.tyba.sharedui.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import java.lang.ref.WeakReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TestHostFixtureTest : UiTest() {
    @Test fun aGraphFindsTheFixtureItWasMadeWith() {
        val graph = testGraph()
        assertSame(graph, fixtureOf(graph).graph)
        assertSame(fixtureOf(graph), fixtureOf(graph))
    }

    @Test fun aGraphIsReleasedOnceItsTestLetsGoOfIt() {
        val graph = releasedGraph()
        repeat(100) {
            if (graph.get() == null) return
            System.gc()
            Thread.sleep(20)
        }
        assertNull(graph.get(), "the graph of a finished test stays in memory")
    }

    // why: a function of its own, so no local variable of the test still holds the graph
    private fun releasedGraph(): WeakReference<TestGraph> = WeakReference(testGraph().also { fixtureOf(it) })

    @Test fun tempDirectoryIsFreshAndExists() {
        val a = tempDirectory("ui")
        val b = tempDirectory("ui")
        assertTrue(systemFileSystem().exists(a))
        assertNotEquals(a, b)
    }

    @Test fun signerProducesAPublicKeyAndSignature() {
        val manifest = "{}".encodeToByteArray()
        val bundle = "body".encodeToByteArray()
        val (publicKey, signature) = signManifestBundle(manifest, bundle)
        assertEquals(32, publicKey.size)
        assertEquals(64, signature.size)
        val (otherKey, otherSignature) = signManifestBundle(manifest, bundle)
        assertFalse(publicKey.contentEquals(otherKey))
        assertFalse(signature.contentEquals(otherSignature))
    }
}
