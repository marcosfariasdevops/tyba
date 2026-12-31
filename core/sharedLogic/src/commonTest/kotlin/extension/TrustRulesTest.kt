package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TrustRulesTest {
    private sealed interface Out
    private data object Ok : Out
    private data class Approval(val domains: Set<String>) : Out
    private data object Rejected : Out

    private fun installed(repo: String, version: String, domains: List<String>) = manifest(domains).copy(version = version).let { InstalledExtension(it.id, repo, it.name, it.version, lenientJson.encodeToString(it), "", "") }

    private class Row(val existing: InstalledExtension?, val repo: String, val version: String, val domains: List<String>, val approved: Boolean, val expected: Out)

    private val a = "https://a.test/index.json"
    private val b = "https://b.test/index.json"

    @Test fun installMatrix() {
        val rows = listOf(
            Row(null, a, "1.0.0", listOf("x.org", "y.org"), false, Approval(setOf("x.org", "y.org"))),
            Row(null, a, "1.0.0", listOf("x.org"), true, Ok),
            Row(null, LOCAL_REPO, "1.0.0", listOf("x.org"), false, Approval(setOf("x.org"))),
            Row(installed(a, "1.0.0", listOf("x.org")), a, "1.1.0", listOf("x.org"), false, Ok),
            Row(installed(a, "1.0.0", listOf("x.org")), a, "1.1.0", listOf("x.org", "n.org"), false, Approval(setOf("n.org"))),
            Row(installed(a, "1.1.0", listOf("x.org")), a, "1.0.0", listOf("x.org"), true, Rejected),
            Row(installed(a, "1.0.0", listOf("x.org")), a, "1.0.0", listOf("x.org"), false, Ok),
            Row(installed(a, "1.0.0", listOf("x.org")), b, "1.0.0", listOf("x.org"), true, Rejected),
            Row(installed(a, "1.0.0", listOf("x.org")), LOCAL_REPO, "1.0.0", listOf("x.org"), true, Rejected),
            Row(installed(LOCAL_REPO, "1.0.0", listOf("x.org")), a, "1.0.0", listOf("x.org"), true, Rejected),
            Row(installed(LOCAL_REPO, "1.1.0", listOf("x.org")), LOCAL_REPO, "1.0.0", listOf("x.org"), false, Ok),
            Row(installed(LOCAL_REPO, "1.0.0", listOf("x.org")), LOCAL_REPO, "1.0.0", listOf("x.org", "n.org"), false, Approval(setOf("n.org"))),
        )
        rows.forEachIndexed { i, r ->
            val incoming = manifest(r.domains).copy(version = r.version)
            val got: Out = try {
                checkInstall(r.existing, incoming, r.repo, if (r.approved) r.domains.toSet() else emptySet())?.let { Approval(it.domains) } ?: Ok
            } catch (_: ExtensionRejected) {
                Rejected
            }
            assertEquals(r.expected, got, "row $i")
        }
    }

    private fun Manifest.hidden(on: Boolean = true) = if (on) copy(capabilities = capabilities + Capability.WEBVIEW) else this

    private class HiddenRow(val had: Boolean?, val has: Boolean, val approved: Boolean, val asks: Boolean)

    @Test fun hiddenBrowserMatrix() {
        val rows = listOf(
            // had: null for a first install, else whether the installed version had it
            HiddenRow(had = null, has = true, approved = false, asks = true),
            HiddenRow(had = null, has = true, approved = true, asks = false),
            HiddenRow(had = null, has = false, approved = false, asks = false),
            HiddenRow(had = false, has = true, approved = false, asks = true),
            HiddenRow(had = false, has = true, approved = true, asks = false),
            HiddenRow(had = true, has = true, approved = false, asks = false),
            HiddenRow(had = true, has = false, approved = false, asks = false),
        )
        for (repo in listOf(a, LOCAL_REPO)) {
            rows.forEachIndexed { i, r ->
                // why: no domains, so nothing else asks
                val m = manifest(domains = emptyList(), userDomains = true)
                val existing = r.had?.let { had -> m.hidden(had).let { InstalledExtension(it.id, repo, it.name, it.version, lenientJson.encodeToString(it), "", "") } }
                val incoming = m.hidden(r.has)
                val expected = if (r.asks) InstallResult.NeedsApproval(incoming, emptySet(), hiddenBrowser = true, isUpdate = existing != null) else null
                assertEquals(expected, checkInstall(existing, incoming, repo, emptySet(), r.approved), "row $i in $repo")
            }
        }
    }

    @Test fun newAddressesAskWithoutNamingAHiddenBrowserItAlreadyHad() {
        val existing = manifest(listOf("x.org")).hidden().let { InstalledExtension(it.id, a, it.name, it.version, lenientJson.encodeToString(it), "", "") }
        val incoming = manifest(listOf("x.org", "n.org")).hidden()
        assertEquals(InstallResult.NeedsApproval(incoming, setOf("n.org"), hiddenBrowser = false, isUpdate = true), checkInstall(existing, incoming, a, emptySet()))
    }

    // why: a manifest of an earlier API major does not decode as a Manifest, but what was approved with it still counts
    @Test fun anInstalledManifestThatNoLongerDecodesKeepsItsHiddenBrowser() {
        val old = """{"id":"test.ext","name":"Test","version":"0.9.0","minApi":"1.40.0","domains":["example.org"],"capabilities":["search","webview","gone"]}"""
        assertEquals(null, checkInstall(InstalledExtension("test.ext", a, "Test", "0.9.0", old, "", ""), manifest().hidden(), a, emptySet()))
    }

    @Test fun aSingleLabelDomainIsNotAWildcard() {
        assertFailsWith<ExtensionRejected> { requireDomain("com") }
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(domains = listOf("com"))) }
        requireDomain("example.com")
        requireDomain("192.168.0.1")
        requireDomain("localhost")
    }

    @Test fun acceptGrantNormalises() {
        assertEquals("video.example.org", acceptGrant(manifest(userDomains = true), "https://Video.Example.org:8080/x"))
        assertFailsWith<ExtensionRejected> { acceptGrant(manifest(), "video.example.org") }
        assertFailsWith<ExtensionRejected> { acceptGrant(manifest(userDomains = true), "bad host/x") }
    }

    @Test fun usableGrantsFilters() {
        assertEquals(listOf("a.org", "b.org"), usableGrants(manifest(userDomains = true), listOf("a.org", "bad/host", "b.org")))
        assertEquals(emptyList(), usableGrants(manifest(), listOf("a.org")))
    }
}
