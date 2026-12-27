package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The JDK gzip streams, independent of Okio's GzipSink/GzipSource, read and write backup files. */
class GzipInteropTest {
    @Test fun jdkGzipRoundTripsTheBackupFormat() = runTest {
        val src = testGraph()
        src.db.settings().put(Setting("theme", "dark"))
        val encoded = src.backup.export()
        val json = GZIPInputStream(encoded.inputStream()).use { it.readBytes() }
        assertTrue("\"theme\"" in json.decodeToString())
        val jdk = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(json) }
        }.toByteArray()
        val dst = testGraph()
        dst.backup.restore(jdk)
        assertEquals("dark", dst.db.settings().get("theme"))
    }
}
