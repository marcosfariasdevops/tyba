package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.ktor.http.Url
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CompatTest {
    @Test fun acceptsSameMajorOlderMinor() = requireLoadable(manifest(minApi = "1.0.0"), api = "1.3.0")

    @Test fun refusesNewerMinApi() {
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.4.0"), api = "1.3.0") }
    }

    @Test fun refusesOtherMajor() {
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.0.0"), api = "2.0.0") }
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "2.0.0"), api = "1.0.0") }
    }

    @Test fun refusesBadDomainsAndVersions() {
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(domains = emptyList())) }
        requireLoadable(manifest(domains = emptyList(), userDomains = true))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(domains = listOf("*.example.org"))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.0")) }
    }

    @Test fun newDomainsNeedApproval() {
        val old = manifest(domains = listOf("a.org"))
        assertEquals(setOf("b.org"), domainsNeedingApproval(old, manifest(domains = listOf("a.org", "b.org"))))
        assertEquals(emptySet(), domainsNeedingApproval(old, manifest(domains = listOf("a.org"))))
        assertEquals(setOf("a.org"), domainsNeedingApproval(null, old))
    }
}

class SigningTest {
    private val keys = Keys()
    private val manifestBytes = lenientJson.encodeToString(manifest()).encodeToByteArray()
    private val bundle = "globalThis.extension = {}".encodeToByteArray()

    @Test fun verifiesSignedExtension() {
        val ext = verifyExtension(keys.public, manifestBytes, bundle, keys.sign(manifestBytes, bundle))
        assertEquals("test.ext", ext.manifest.id)
    }

    @Test fun refusesTamperedBundleOrManifest() {
        val sig = keys.sign(manifestBytes, bundle)
        assertFailsWith<ExtensionRejected> { verifyExtension(keys.public, manifestBytes, bundle + 1, sig) }
        val widened = lenientJson.encodeToString(manifest(domains = listOf("example.org", "evil.com"))).encodeToByteArray()
        assertFailsWith<ExtensionRejected> { verifyExtension(keys.public, widened, bundle, sig) }
        assertFailsWith<ExtensionRejected> { verifyExtension(Keys().public, manifestBytes, bundle, sig) }
        assertFailsWith<ExtensionRejected> { verifyExtension(keys.public, manifestBytes, bundle, "not base64!") }
    }

    @Test fun trustOnFirstUseThenPin() {
        assertIs<KeyCheck.FirstUse>(checkRepoKey(null, keys.public))
        assertEquals(KeyCheck.Trusted, checkRepoKey(keys.public.copyOf(), keys.public))
        assertEquals(KeyCheck.Mismatch, checkRepoKey(Keys().public, keys.public))
        assertEquals(39, fingerprint(keys.public).length)
    }
}

class AllowlistTest {
    private val domains = listOf("example.org")

    @Test fun matchesHostAndSubdomainsOnly() {
        assertTrue(isAllowed(Url("https://example.org/x"), domains))
        assertTrue(isAllowed(Url("https://cdn.Example.org/x"), domains))
        assertFalse(isAllowed(Url("https://notexample.org/"), domains))
        assertFalse(isAllowed(Url("https://example.org.evil.com/"), domains))
        assertFalse(isAllowed(Url("https://example.org@evil.com/"), domains))
        assertFalse(isAllowed(Url("file:///etc/passwd"), domains))
    }

    @Test fun refusesRedirectOffTheList() = runTest {
        val http = AllowlistedHttp(domains) { req ->
            if (req.url.contains("example.org")) {
                HttpResponse(req.url, 302, mapOf("location" to "https://evil.com/"), "")
            } else {
                error("must not be fetched: ${req.url}")
            }
        }
        assertFailsWith<ExtensionRejected> { http.fetch(HttpRequest("https://example.org/a")) }
    }

    @Test fun followsRedirectOnTheList() = runTest {
        val http = AllowlistedHttp(domains) { req ->
            if (req.url.endsWith("/a")) {
                HttpResponse(req.url, 301, mapOf("location" to "/b"), "")
            } else {
                HttpResponse(req.url, 200, emptyMap(), "done")
            }
        }
        val res = http.fetch(HttpRequest("https://example.org/a"))
        assertEquals("https://example.org/b", res.url)
        assertEquals("done", res.body)
    }
}
