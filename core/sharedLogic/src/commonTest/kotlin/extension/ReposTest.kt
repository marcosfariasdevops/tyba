package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ExtensionRestore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.KdfParams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RoomBackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.restoreTrustingRepos
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressHour
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressLogPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.storeWrites
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val BUNDLE =
    """globalThis.extension = { async uploads(id) { store.set("seen", id); return { items: [] }; } };"""

private val ALL = setOf("example.org", "new.org")

class ReposTest {
    private val keys = Keys()
    private var bundle = BUNDLE
    private var tampered = false
    private var man = manifest()

    private fun entry(): IndexEntry {
        val mb = lenientJson.encodeToString(man).encodeToByteArray()
        return IndexEntry(man.id, man.name, man.version, "m.json", "b.js", keys.sign(mb, BUNDLE.encodeToByteArray()))
    }

    private fun lib(key: ByteArray = keys.public): TestGraph = testGraph(
        HttpClient(
            MockEngine { req ->
                val body = when (req.url.encodedPath) {
                    "/index.json" -> lenientJson.encodeToString(RepoIndex(Base64.encode(key), listOf(entry())))
                    "/m.json" -> lenientJson.encodeToString(man)
                    "/b.js" -> if (tampered) "$bundle//x" else bundle
                    else -> return@MockEngine respond("", HttpStatusCode.NotFound)
                }
                respond(body)
            },
        ) { expectSuccess = true },
    )

    private val url = "https://repo.test/index.json"

    @Test fun normalizes() {
        assertEquals(url, normalizeRepoUrl(" repo.test "))
        assertFailsWith<ExtensionRejected> { normalizeRepoUrl("http://a.b/x/y.json") }
        assertEquals("http://localhost:8080/x.json", normalizeRepoUrl("http://localhost:8080/x.json"))
        assertEquals("http://127.0.0.1/r/index.json", normalizeRepoUrl("http://127.0.0.1/r"))
        assertFailsWith<ExtensionRejected> { normalizeRepoUrl("ftp://a.b") }
        assertEquals("video.example.org", normalizeDomain("https://Video.Example.org:8080/path"))
    }

    @Test fun refusesOversizedDownloads() = runBlocking<Unit> {
        fun big(n: Int) = testGraph(HttpClient(MockEngine { respond("x".repeat(n)) }) { expectSuccess = true })
        assertFailsWith<ExtensionRejected> { big(1024 * 1024 + 1).extensions.previewRepo("repo.test") }
        val l = big(16 * 1024 * 1024 + 1)
        l.db.extensions().insertRepos(listOf(Repo(url, Base64.encode(keys.public))))
        assertFailsWith<ExtensionRejected> { l.extensions.install(url, entry(), approved = ALL) }
    }

    @Test fun storeRefusesOversizedEntries() = runBlocking<Unit> {
        val store = lib().let { l -> DbExtensionStore("test.ext", emptyList(), l.db.extensions(), l.storeWrites) }
        assertFailsWith<ExtensionRejected> { store.set("k".repeat(257), "v") }
        assertFailsWith<ExtensionRejected> { store.set("k", "v".repeat(1024 * 1024 + 1)) }
        repeat(1000) { store.set("k$it", "v") }
        assertFailsWith<ExtensionRejected> { store.set("extra", "v") }
        store.set("k0", "w")
        store.set("k1", null)
        store.set("extra", "v")
    }

    @Test fun trustFlow() = runBlocking<Unit> {
        val l = lib()
        val p = l.extensions.previewRepo("repo.test")
        assertEquals(KeyCheck.FirstUse(fingerprint(keys.public)), p.key)
        l.extensions.trustRepo(p)
        assertEquals(fingerprint(keys.public), l.db.extensions().repo(url)!!.fingerprint())
        assertEquals(KeyCheck.Trusted, l.extensions.previewRepo("repo.test").key)
    }

    @Test fun mismatch() = runBlocking<Unit> {
        val l = lib()
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        val other = lib(Keys().public)
        other.extensions.trustRepo(other.extensions.previewRepo("repo.test"))
        val bad = RepoPreview(url, other.extensions.previewRepo("repo.test").index, KeyCheck.Mismatch)
        assertFailsWith<ExtensionRejected> { l.extensions.trustRepo(bad) }
    }

    @Test fun installUpdateTamper() = runBlocking<Unit> {
        val l = lib()
        assertFailsWith<ExtensionRejected> { l.extensions.install(url, entry()) }
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        assertEquals(InstallResult.NeedsApproval(man, setOf("example.org"), hiddenBrowser = false, isUpdate = false), l.extensions.install(url, entry()))
        assertNull(l.db.extensions().installed("test.ext"))
        assertEquals(InstallResult.Installed, l.extensions.install(url, entry(), approved = ALL))
        assertEquals(InstallResult.Installed, l.extensions.install(url, entry()))
        man = manifest(domains = listOf("example.org", "new.org"))
        assertEquals(InstallResult.NeedsApproval(man, setOf("new.org"), hiddenBrowser = false, isUpdate = true), l.extensions.install(url, entry()))
        tampered = true
        assertFailsWith<ExtensionRejected> { l.extensions.install(url, entry(), approved = ALL) }
        tampered = false
        val asked = listOf(AddressHour(0, listOf(AddressCount("a.example", "/browse", 1))))
        l.prefs.set(AddressLogPref, mapOf("test.ext" to asked, "other" to asked))
        l.extensions.uninstall("test.ext")
        assertNull(l.db.extensions().installed("test.ext"))
        assertEquals(setOf("other"), l.prefs.prefValue(AddressLogPref).keys)
    }

    @Test fun grants() = runBlocking<Unit> {
        val l = lib()
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        l.extensions.install(url, entry(), approved = ALL)
        assertFailsWith<ExtensionRejected> { l.extensions.addGrant("test.ext", "video.example.org") }
        man = manifest(userDomains = true)
        l.extensions.install(url, entry(), approved = ALL)
        l.extensions.addGrant("test.ext", "https://Video.Example.org/path")
        assertEquals(listOf("video.example.org"), l.db.extensions().grantsOf("test.ext"))
        l.extensions.removeGrant("test.ext", "video.example.org")
        assertTrue(l.db.extensions().grantsOf("test.ext").isEmpty())
    }

    @Test fun updateDroppingUserDomainsStillLoads() = runBlocking<Unit> {
        val l = lib()
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        man = manifest(userDomains = true)
        l.extensions.install(url, entry(), approved = ALL)
        l.extensions.addGrant("test.ext", "video.example.org")
        man = manifest()
        l.extensions.install(url, entry(), approved = ALL)
        l.extensions.openRuntime("test.ext")!!.use { assertEquals(0, it.uploads("x").items.size) }
    }

    @Test fun runtimeStoreAndRemove() = runBlocking<Unit> {
        val l = lib()
        assertNull(l.extensions.openRuntime("test.ext"))
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        l.extensions.install(url, entry(), approved = ALL)
        l.extensions.openRuntime("test.ext")!!.use { assertEquals(0, it.uploads("x").items.size) }
        l.storeWrites.await()
        assertEquals("x", l.db.extensions().storeOf("test.ext").single().value)
        assertNotNull(l.extensions.openRuntime("test.ext")).close()
        l.db.extensions().addGrants(listOf(Grant("test.ext", "video.example.org")))
        l.extensions.removeRepo(url)
        assertTrue(l.db.extensions().grantsOf("test.ext").isEmpty())
        assertTrue(l.db.extensions().listRepos().isEmpty())
        assertNull(l.db.extensions().installed("test.ext"))
    }

    @Test fun restoredGrantsApplyToRepoInstall() = runBlocking<Unit> {
        val l = lib()
        man = manifest(userDomains = true)
        l.db.extensions().addGrants(listOf(Grant("test.ext", "video.example.org")))
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        l.extensions.install(url, entry(), approved = ALL)
        assertEquals(listOf("video.example.org"), l.db.extensions().grantsOf("test.ext"))
    }

    @Test fun pendingGrantCheckedAtInstall() = runBlocking<Unit> {
        val l = lib()
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        suspend fun seed() = l.db.extensions().addGrants(listOf(Grant("test.ext", "video.example.org"), Grant("test.ext", "bad host")))
        seed()
        l.extensions.install(url, entry(), approved = ALL)
        assertTrue(l.db.extensions().grantsOf("test.ext").isEmpty())
        l.extensions.uninstall("test.ext")
        seed()
        man = manifest(userDomains = true)
        l.extensions.install(url, entry(), approved = ALL)
        assertEquals(listOf("video.example.org"), l.db.extensions().grantsOf("test.ext"))
    }

    @Test fun noOrphanGrants() = runBlocking<Unit> {
        suspend fun installed(): TestGraph = lib().also {
            man = manifest(userDomains = true)
            it.extensions.trustRepo(it.extensions.previewRepo("repo.test"))
            it.extensions.install(url, entry(), approved = ALL)
            it.extensions.addGrant("test.ext", "video.example.org")
        }
        fun backup(key: ByteArray) = testGraph().let { s ->
            runBlocking {
                s.db.extensions().insertRepos(listOf(io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo(url, Base64.encode(key))))
                s.backup.export()
            }
        }
        installed().let {
            it.extensions.uninstall("test.ext")
            assertTrue(it.db.extensions().listGrants().isEmpty())
        }
        installed().let {
            it.extensions.removeRepo(url)
            assertTrue(it.db.extensions().listGrants().isEmpty())
        }
        installed().let {
            it.backup.restore(it.backup.previewRestore(backup(keys.public)), trusted = emptySet(), mode = RestoreMode.REPLACE)
            assertTrue(it.db.extensions().grantsOf("test.ext").isEmpty())
        }
        installed().let {
            it.backup.restore(it.backup.previewRestore(backup(Keys().public)), trusted = setOf(url))
            assertNull(it.db.extensions().installed("test.ext"))
            assertTrue(it.db.extensions().listGrants().isEmpty())
        }
    }

    @Test fun approvalCoversOnlyTheDomainsShown() = runBlocking<Unit> {
        val l = lib()
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        man = manifest(domains = listOf("example.org", "new.org"))
        assertEquals(InstallResult.NeedsApproval(man, setOf("example.org", "new.org"), hiddenBrowser = false, isUpdate = false), l.extensions.install(url, entry(), approved = setOf("example.org")))
        assertNull(l.db.extensions().installed("test.ext"))
    }

    @Test fun refusesDowngrade() = runBlocking<Unit> {
        val l = lib()
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        l.extensions.install(url, entry(), approved = ALL)
        man = manifest().copy(version = "0.9.0")
        assertFailsWith<ExtensionRejected> { l.extensions.install(url, entry(), approved = ALL) }
        assertEquals("1.0.0", l.db.extensions().installed("test.ext")!!.version)
        man = manifest().copy(version = "1.1.0")
        assertEquals(InstallResult.Installed, l.extensions.install(url, entry(), approved = ALL))
        assertTrue(isNewerVersion("1.10.0", "1.9.0"))
        assertTrue(!isNewerVersion("1.0.0", "1.0.0"))
        assertTrue(!isNewerVersion("0.9.0", "1.0.0"))
        assertTrue(!isNewerVersion("bad", "1.0.0"))
    }

    @Test fun restoreInstallsTheBackedUpExtensionsAgainWithTheirGrantsAndStore() = runBlocking<Unit> {
        man = manifest(userDomains = true)
        val src = lib()
        src.extensions.trustRepo(src.extensions.previewRepo("repo.test"))
        src.extensions.install(url, entry(), approved = ALL)
        src.extensions.addGrant("test.ext", "video.example.org")
        src.db.extensions().putStore(io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredValue("test.ext", "token", "t1"))
        val bytes = (src.backup as RoomBackupRepository).export(BackupSection.entries.toSet(), "password", KdfParams(1, 8, 1))
        val dst = lib()
        val r = dst.backup.previewRestore(bytes, "password").let { dst.backup.restore(it, trusted = it.repos.map { r -> r.url }.toSet()) }
        assertEquals(listOf(ExtensionRestore("test.ext", "Test", true)), r.extensions)
        assertEquals(listOf("video.example.org"), dst.db.extensions().grantsOf("test.ext"))
        assertEquals(listOf("t1"), dst.db.extensions().storeOf("test.ext").map { it.value })
        assertTrue(dst.db.extensions().installed("test.ext")!!.code.isNotEmpty())
    }

    @Test fun aBackupWithoutSecretsInstallsTheExtensionButNotItsStore() = runBlocking<Unit> {
        val src = lib()
        src.extensions.trustRepo(src.extensions.previewRepo("repo.test"))
        src.extensions.install(url, entry(), approved = ALL)
        src.db.extensions().putStore(io.gitlab.marcosfariasdev.tyba.sharedlogic.database.StoredValue("test.ext", "token", "t1"))
        val dst = lib()
        dst.restoreTrustingRepos(src.backup.export())
        assertTrue(dst.db.extensions().installed("test.ext") != null)
        assertEquals(emptyList(), dst.db.extensions().storeOf("test.ext"))
    }

    @Test fun anExtensionThatNowNeedsNewDomainsIsReportedNotInstalled() = runBlocking<Unit> {
        val src = lib()
        src.extensions.trustRepo(src.extensions.previewRepo("repo.test"))
        src.extensions.install(url, entry(), approved = ALL)
        val bytes = src.backup.export()
        man = manifest(domains = listOf("example.org", "new.org"))
        val dst = lib()
        val r = dst.restoreTrustingRepos(bytes)
        assertEquals(false, r.extensions.single().installed)
        assertTrue("new.org" in r.extensions.single().reason!!)
        assertEquals(null, dst.db.extensions().installed("test.ext"))
    }

    private fun hidden(m: Manifest) = m.copy(capabilities = m.capabilities + Capability.WEBVIEW)

    @Test fun theHiddenBrowserIsApprovedOnceAndAgainAfterAnUninstall() = runBlocking<Unit> {
        man = hidden(manifest())
        val l = lib()
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        val asked = InstallResult.NeedsApproval(man, setOf("example.org"), hiddenBrowser = true, isUpdate = false)
        assertEquals(asked, l.extensions.install(url, entry()))
        assertEquals(asked, l.extensions.install(url, entry(), approved = ALL), "the addresses alone do not approve it")
        assertNull(l.db.extensions().installed("test.ext"))
        assertEquals(InstallResult.Installed, l.extensions.install(url, entry(), approved = ALL, approvedHiddenBrowser = true))
        assertEquals(InstallResult.Installed, l.extensions.install(url, entry()))
        l.extensions.uninstall("test.ext")
        assertEquals(asked, l.extensions.install(url, entry()))
    }

    @Test fun anUpdateThatAddsTheHiddenBrowserAsksWithNoNewAddress() = runBlocking<Unit> {
        val l = lib()
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        l.extensions.install(url, entry(), approved = ALL)
        man = hidden(manifest()).copy(version = "1.1.0")
        assertEquals(InstallResult.NeedsApproval(man, emptySet(), hiddenBrowser = true, isUpdate = true), l.extensions.install(url, entry()))
        assertEquals("1.0.0", l.db.extensions().installed("test.ext")!!.version)
        assertEquals(InstallResult.Installed, l.extensions.install(url, entry(), approvedHiddenBrowser = true))
        assertEquals("1.1.0", l.db.extensions().installed("test.ext")!!.version)
    }

    @Test fun aRestoredExtensionKeepsTheHiddenBrowserItHad() = runBlocking<Unit> {
        man = hidden(manifest())
        val src = lib()
        src.extensions.trustRepo(src.extensions.previewRepo("repo.test"))
        src.extensions.install(url, entry(), approved = ALL, approvedHiddenBrowser = true)
        val dst = lib()
        assertEquals(true, dst.restoreTrustingRepos(src.backup.export()).extensions.single().installed)
    }

    @Test fun aRestoreDoesNotBringTheHiddenBrowserToAnExtensionThatHadNone() = runBlocking<Unit> {
        val src = lib()
        src.extensions.trustRepo(src.extensions.previewRepo("repo.test"))
        src.extensions.install(url, entry(), approved = ALL)
        val bytes = src.backup.export()
        man = hidden(manifest())
        val dst = lib()
        val r = dst.restoreTrustingRepos(bytes).extensions.single()
        assertEquals(false, r.installed)
        assertTrue("hidden browser" in r.reason!!)
        assertNull(dst.db.extensions().installed("test.ext"))
    }

    // why: a backup made before the hidden browser needed approval has no such field
    @Test fun aBackupThatDoesNotSayCountsTheHiddenBrowserAsApproved() = runBlocking<Unit> {
        man = hidden(manifest())
        val l = lib()
        l.extensions.trustRepo(l.extensions.previewRepo("repo.test"))
        val backed = BExtension("test.ext", url, "Test", "1.0.0", domains = listOf("example.org"))
        assertNull(backed.hiddenBrowser)
        assertEquals(listOf(ExtensionRestore("test.ext", "Test", true)), reinstallExtensions(l.db, l.extensions, listOf(backed)))
        assertTrue(l.db.extensions().installed("test.ext") != null)
    }

    @Test fun anUntrustedRepoIsNotFetched() = runBlocking<Unit> {
        val src = lib()
        src.extensions.trustRepo(src.extensions.previewRepo("repo.test"))
        src.extensions.install(url, entry(), approved = ALL)
        val dst = lib()
        val r = dst.backup.restore(dst.backup.previewRestore(src.backup.export()), trusted = emptySet())
        assertEquals("repo not trusted", r.extensions.single().reason)
    }
}
