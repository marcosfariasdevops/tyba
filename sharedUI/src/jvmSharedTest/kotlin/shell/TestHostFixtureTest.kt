package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedui.signManifestBundle
import io.gitlab.marcosfariasdev.tyba.sharedui.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedui.weakFixtureMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TestHostFixtureTest {
    @Test fun weakFixtureMapHoldsValues() {
        val map = weakFixtureMap<String, Int>()
        map["a"] = 1
        assertEquals(1, map["a"])
        map["a"] = 2
        assertEquals(2, map["a"])
    }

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
