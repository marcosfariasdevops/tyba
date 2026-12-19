package io.gitlab.marcosfariasdev.tyba.sharedlogic

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.writeBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TestPlatformTest {
    @Test fun tempPathsAreFreshAndDirectoriesExist() {
        val a = tempDirectory("helpers")
        val b = tempDirectory("helpers")
        val fs = systemFileSystem()
        assertTrue(fs.exists(a))
        assertTrue(fs.exists(b))
        assertNotEquals(a, b)
        val missing = tempFile("helpers", ".tmp", exists = false)
        assertFalse(fs.exists(missing))
    }

    @Test fun zipAndGzipRoundTrip() {
        val dir = tempDirectory("helpers")
        val zip = dir / "pack.zip"
        zip.writeBytes(zipOf("a" to "one", "b" to "two"))
        assertEquals(listOf("a", "b"), testZipEntryNames(zip.readBytes()))
        assertEquals("payload", gunzipText(gzipOf("payload")))
    }
}
