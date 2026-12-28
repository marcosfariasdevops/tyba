package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class ManifestDecodingTest {
    private fun installed(manifest: String) = InstalledExtension("x", "repo", "X", "1.0.0", manifest, "", "")

    private fun manifest(version: String) = """{"id":"x","name":"X","version":"$version","apiVersion":"1.0.0","minApi":"1.0.0","audience":"general","domains":["example.com"],"capabilities":[]}"""

    // why: each read of the installed list brings the same text as a new string, and every observer decoded it again (#2251)
    @Test fun oneManifestTextIsDecodedOnce() {
        val first = installed(manifest("1.0.0")).parsedManifest()
        assertSame(first, installed(StringBuilder(manifest("1.0.0")).toString()).parsedManifest())
    }

    @Test fun anUpdatedManifestIsDecodedAnew() {
        val old = installed(manifest("1.0.0")).parsedManifest()
        val new = installed(manifest("1.0.1")).parsedManifest()
        assertNotSame(old, new)
        assertEquals("1.0.1", new.version)
    }

    @Test fun aManifestThatDoesNotDecodeFailsEveryTime() {
        repeat(2) { assertFails { installed("{").parsedManifest() } }
    }
}
