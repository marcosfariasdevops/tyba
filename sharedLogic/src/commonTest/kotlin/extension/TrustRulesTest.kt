package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TrustRulesTest {
    private sealed interface Out
    private data object Ok : Out
    private data class Approval(val domains: Set<String>) : Out
    private data object Rejected : Out

    private fun installed(repo: String, version: String, domains: List<String>) =
        manifest(domains).copy(version = version).let { InstalledExtension(it.id, repo, it.name, it.version, lenientJson.encodeToString(it), "", "") }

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
