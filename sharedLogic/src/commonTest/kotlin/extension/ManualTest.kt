package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.API_VERSION
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.storeWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.testZipBytes
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import okio.Buffer
import kotlin.io.encoding.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val CODE = """globalThis.extension = { async uploads(id) { return { items: [] }; } };"""

// why: an Error (out of memory, a broken JVM) is not an Exception, so a test throws one of its own
private class WriteFatal : Error("fatal")

class ManualTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private val manifestBytes = lenientJson.encodeToString(manifest()).encodeToByteArray()

    private fun zip(vararg files: Pair<String, String>): ByteArray = testZipBytes(files.map { it.first to it.second.encodeToByteArray() })

    private fun tar(vararg files: Pair<String, String>): ByteArray {
        val out = Buffer()
        files.forEach { (n, c) ->
            val body = c.encodeToByteArray()
            val h = ByteArray(512)
            n.encodeToByteArray().copyInto(h)
            (body.size.toString(8).padStart(11, '0') + "\u0000").encodeToByteArray().copyInto(h, 124)
            h[156] = '0'.code.toByte()
            "ustar\u0000".encodeToByteArray().copyInto(h, 257)
            out.write(h)
            out.write(body)
            out.write(ByteArray((512 - body.size % 512) % 512))
        }
        out.write(ByteArray(1024))
        return out.readByteArray()
    }

    private fun gzip(b: ByteArray) = gzipBytes(b)

    private val m = manifestBytes.decodeToString()

    private fun tarWithSize(size: String): ByteArray = ByteArray(512).also {
        "a.txt".encodeToByteArray().copyInto(it)
        size.encodeToByteArray().copyInto(it, 124)
        it[156] = '5'.code.toByte()
    } + ByteArray(1024)

    @Test fun negativeTarSizeIsRejected() {
        assertFailsWith<ExtensionRejected> { readExtensionArchive(gzip(tarWithSize("-2000"))) }
    }

    // why: the nightly fuzz input of #1552, a gzip header whose checksum covers an empty extra field and ends there
    @Test fun aGzipHeaderThatEndsAtAnEmptyExtraFieldIsRejected() {
        assertFailsWith<ExtensionRejected> { readExtensionArchive(Base64.decode("H4usL0OJEQAAEQAA")) }
    }

    @Test fun bundleComesFromTheManifestsFolder() {
        assertFailsWith<ExtensionRejected> {
            readExtensionArchive(zip("a/manifest.json" to m, "b/manifest.json" to m, "a/dist/index.js" to CODE, "b/dist/index.js" to CODE))
        }
        assertFailsWith<ExtensionRejected> { readExtensionArchive(zip("ext/manifest.json" to m, "other/index.js" to CODE)) }
        assertEquals(CODE, readExtensionArchive(zip("manifest.json" to m, "dist/index.js" to CODE, "docs/a/index.js" to "x")).bundleBytes.decodeToString())
    }

    @Test fun storeWritesAreVisibleToTheNextRuntime() = runBlocking<Unit> {
        val l = testGraph()
        val code = """globalThis.extension = { async uploads(id) { if (id !== "0" && store.get("seen") !== String(Number(id) - 1)) throw new Error("lost " + id); store.set("seen", id); return { items: [] }; } };"""
        l.extensions.installUnsigned(parseUnsignedExtension(manifestBytes, code.encodeToByteArray()), approved = setOf("example.org"))
        repeat(40) { i -> l.extensions.openRuntime("test.ext")!!.use { it.uploads(i.toString()) } }
    }

    @Test fun aStoreWriteThatThrowsAnErrorDoesNotStopTheWritesAfterIt() = runBlocking<Unit> {
        val scope = CoroutineScope(SupervisorJob() + threads.dispatcher + CoroutineExceptionHandler { _, _ -> })
        val writes = StoreWrites(scope)
        val ran = CompletableDeferred<Unit>()
        writes.trySend { throw WriteFatal() }
        writes.trySend { ran.complete(Unit) }
        try {
            withTimeout(10_000) { ran.await() }
        } finally {
            scope.cancel()
        }
    }

    @Test fun awaitingStoreWritesWaitsForAWriteStuckInTheDatabase() = runBlocking<Unit> {
        val l = testGraph()
        l.extensions.installUnsigned(parseUnsignedExtension(manifestBytes, CODE.encodeToByteArray()), approved = setOf("example.org"))
        val held = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        launch(threads.dispatcher) {
            l.db.useWriterConnection { tx ->
                tx.immediateTransaction {
                    held.complete(Unit)
                    release.await()
                }
            }
        }
        held.await()
        DbExtensionStore("test.ext", emptyList(), l.db.extensions(), l.storeWrites).set("seen", "1")
        val flushed = async { l.storeWrites.await() }
        try {
            // why: the write cannot finish while the transaction holds the writer, so the wait must not either
            assertNull(withTimeoutOrNull(300) { flushed.await() })
        } finally {
            release.complete(Unit)
        }
        flushed.await()
        assertEquals("1", l.db.extensions().storeOf("test.ext").single().value)
    }

    // why: the test graph's background scope is Unconfined, so its work runs on the caller as its database does; a write on another thread resumes its awaiting caller there, after the test that made it may have ended
    @Test fun storeWritesRunOnTheBackgroundScope() {
        val l = testGraph()
        var written = false
        l.storeWrites.trySend { written = true }
        assertTrue(written, "the write runs at once on the graph's Unconfined background scope")
    }

    @Test fun readsArchives() {
        assertEquals(CODE, readExtensionArchive(zip("manifest.json" to m, "index.js" to CODE)).bundleBytes.decodeToString())
        val folder = arrayOf("ext/manifest.json" to m, "ext/src/index.js" to "src", "ext/dist/index.js" to CODE)
        assertEquals(CODE, readExtensionArchive(zip(*folder)).bundleBytes.decodeToString())
        assertEquals(CODE, readExtensionArchive(tar(*folder)).bundleBytes.decodeToString())
        assertEquals("test.ext", readExtensionArchive(gzip(tar("./manifest.json" to m, "./bundle.js" to CODE))).manifest.id)
        assertFailsWith<ExtensionRejected> { readExtensionArchive(zip("index.js" to CODE)) }
        assertFailsWith<ExtensionRejected> { readExtensionArchive(zip("manifest.json" to m, "a.js" to CODE, "b.js" to CODE)) }
        assertFailsWith<ExtensionRejected> { readExtensionArchive(CODE.encodeToByteArray()) }
        assertFailsWith<ExtensionRejected> { parseUnsignedExtension("{".encodeToByteArray(), CODE.encodeToByteArray()) }
    }

    private fun rejection(json: String) = assertFailsWith<ExtensionRejected> { parseUnsignedExtension(json.encodeToByteArray(), CODE.encodeToByteArray()) }.message.orEmpty()

    private fun manifestJson(minApi: String = "2.0.0", extra: String = "") = """{"id":"test.ext","name":"T","version":"1.0.0","minApi":"$minApi","audience":"general","domains":["example.org"],"capabilities":["search"$extra]}"""

    @Test fun aNewerManifestReadsAsNeedingAnAppUpdate() {
        assertTrue("needs API 2.99.0; update the app" in rejection(manifestJson("2.99.0", ",\"teleport\"")))
        assertTrue("targets API 3.0.0; update the app" in rejection(manifestJson("3.0.0", ",\"teleport\"")))
        assertTrue("bad manifest" in rejection(manifestJson("2.0.0", ",\"teleport\"")))
    }

    @Test fun anOlderMajorAsksToUpdateTheExtensionBeforeDecoding() {
        val old = manifestJson("1.40.0").replace(""","audience":"general"""", "")
        assertEquals("test.ext targets API 1.40.0; update the extension (this app speaks $API_VERSION)", rejection(old))
    }

    @Test fun aMissingAudienceHasAnUpdateMessage() {
        val undeclared = manifestJson().replace(""","audience":"general"""", "")
        assertEquals("test.ext declares no audience; update the extension", rejection(undeclared))
    }

    @Test fun aNullAudienceReadsAsUndeclared() {
        val unset = manifestJson().replace(""""audience":"general"""", """"audience":null""")
        assertEquals("test.ext declares no audience; update the extension", rejection(unset))
    }

    @Test fun ignoresNsfwInTheManifest() {
        val json = manifestJson().replace("}", ""","nsfw":true}""")
        val extension = parseUnsignedExtension(json.encodeToByteArray(), CODE.encodeToByteArray())
        assertEquals(Audience.GENERAL, extension.manifest.audience)
    }

    @Test fun installsRunsAndStaysOutOfBackups() = runBlocking<Unit> {
        val l = testGraph()
        val ext = parseUnsignedExtension(manifestBytes, CODE.encodeToByteArray())
        assertEquals(InstallResult.NeedsApproval(ext.manifest, setOf("example.org"), hiddenBrowser = false, isUpdate = false), l.extensions.installUnsigned(ext))
        assertEquals(InstallResult.Installed, l.extensions.installUnsigned(ext, approved = setOf("example.org")))
        assertTrue(l.db.extensions().installed("test.ext")!!.isLocal)
        l.extensions.openRuntime("test.ext")!!.use { assertEquals(0, it.uploads("x").items.size) }
        assertEquals(InstallResult.Installed, l.extensions.installUnsigned(ext))
        assertFalse(LOCAL_REPO in l.backup.export().decodeToString())
        l.extensions.uninstall("test.ext")
        assertEquals(null, l.extensions.openRuntime("test.ext"))
    }

    @Test fun unsignedApprovalCoversOnlyTheDomainsShown() = runBlocking<Unit> {
        val l = testGraph()
        val two = lenientJson.encodeToString(manifest(domains = listOf("example.org", "b.org"))).encodeToByteArray()
        val ext = parseUnsignedExtension(two, CODE.encodeToByteArray())
        assertEquals(InstallResult.NeedsApproval(ext.manifest, setOf("example.org", "b.org"), hiddenBrowser = false, isUpdate = false), l.extensions.installUnsigned(ext, approved = setOf("example.org")))
        assertEquals(null, l.db.extensions().installed("test.ext"))
    }

    @Test fun aManualInstallAsksForTheHiddenBrowserToo() = runBlocking<Unit> {
        val l = testGraph()
        val m = manifest().let { it.copy(capabilities = it.capabilities + Capability.WEBVIEW) }
        val ext = parseUnsignedExtension(lenientJson.encodeToString(m).encodeToByteArray(), CODE.encodeToByteArray())
        assertEquals(InstallResult.NeedsApproval(m, setOf("example.org"), hiddenBrowser = true, isUpdate = false), l.extensions.installUnsigned(ext, approved = setOf("example.org")))
        assertEquals(InstallResult.Installed, l.extensions.installUnsigned(ext, approved = setOf("example.org"), approvedHiddenBrowser = true))
    }

    @Test fun grantsDoNotOutliveUninstall() = runBlocking<Unit> {
        val l = testGraph()
        val dao = l.db.extensions()
        val ext = parseUnsignedExtension(manifestBytes, CODE.encodeToByteArray())
        l.extensions.installUnsigned(ext, approved = setOf("example.org"))
        dao.addGrants(listOf(Grant("test.ext", "video.example.org")))
        l.extensions.uninstall("test.ext")
        assertTrue(dao.grantsOf("test.ext").isEmpty())
        dao.addGrants(listOf(Grant("test.ext", "video.example.org")))
        l.extensions.installUnsigned(ext, approved = setOf("example.org"))
        assertTrue(dao.grantsOf("test.ext").isEmpty())
    }

    @Test fun appleDoubleEntriesAreIgnored() {
        val ext = readExtensionArchive(tar("manifest.json" to m, "main.js" to CODE, "._main.js" to "binary", "._manifest.json" to "binary"))
        assertEquals(CODE, ext.bundleBytes.decodeToString())
    }

    @Test fun invalidUtf8IsRejectedAtInstall() {
        assertFailsWith<ExtensionRejected> { parseUnsignedExtension(manifestBytes, byteArrayOf(0xff.toByte(), 0xfe.toByte())) }
        assertFailsWith<ExtensionRejected> { parseUnsignedExtension(manifestBytes + 0xff.toByte(), CODE.encodeToByteArray()) }
        val keys = Keys()
        val bad = CODE.encodeToByteArray() + 0xc3.toByte()
        assertFailsWith<ExtensionRejected> { verifyExtension(keys.public, manifestBytes, bad, keys.sign(manifestBytes, bad)) }
    }

    @Test fun anExtensionStoreHasATotalCap() = runBlocking<Unit> {
        val store = testGraph().let { l -> DbExtensionStore("test.ext", emptyList(), l.db.extensions(), l.storeWrites) }
        val chunk = "a".repeat(1024 * 1024)
        repeat(7) { store.set("k$it", chunk) }
        assertFailsWith<ExtensionRejected> { repeat(3) { store.set("j$it", chunk) } }
        store.set("k0", null)
        store.set("again", chunk)
    }

    @Test fun zipTotalIsCapped() {
        val big = "a".repeat(9 shl 20)
        assertFailsWith<ExtensionRejected> { readExtensionArchive(zip("manifest.json" to m, "a.txt" to big, "b.txt" to big, "index.js" to CODE)) }
    }
}
