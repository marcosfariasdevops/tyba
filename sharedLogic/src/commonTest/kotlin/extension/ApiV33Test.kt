package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ApiV33Test {
    private val specs = listOf(
        SettingSpec("server", "server", "Server"),
        SettingSpec("user", "text", "User"),
        SettingSpec("password", "secret", "Password"),
    )
    private fun selfHosted() = manifest(userDomains = true).copy(domains = emptyList(), settings = specs)
    private val readBundle = """globalThis.extension = { async search(q) { return { items: [{ id: String(settings.get(q)), type: "video", title: "t", url: "https://example.org/" }] }; } };"""
    private val none = HttpFetcher { error("no network") }

    private suspend fun read(key: String, settings: Map<String, String>) = ExtensionRuntime.load(VerifiedExtension(selfHosted(), readBundle), none, MemoryStore(), settings = settings).use { it.search(key).items.single().id }

    @Test fun minApi() {
        requireLoadable(manifest(userDomains = true))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "3.0.0")) }
    }

    @Test fun validatesSelfHostedSettings() {
        requireLoadable(selfHosted())
        assertFailsWith<ExtensionRejected> { requireLoadable(selfHosted().copy(userDomains = false, domains = listOf("example.org"))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(selfHosted().copy(settings = listOf(SettingSpec("password", "secret", "Password", default = "x")))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(selfHosted().copy(settings = listOf(SettingSpec("user", "text")))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(selfHosted().copy(settings = listOf(SettingSpec("server", "server", "S", default = "http://nas:80")))) }
        requireLoadable(selfHosted().copy(settings = listOf(SettingSpec("c", "color"))))
    }

    @Test fun settingsGetReadsTheThreeTypes() = runTest {
        val given = mapOf("server" to "HTTP://NAS:8096/", "user" to "alice", "password" to "pw")
        assertEquals("http://nas:8096", read("server", given))
        assertEquals("alice", read("user", given))
        assertEquals("pw", read("password", given))
        assertEquals("null", read("server", mapOf("server" to "ftp://x")))
    }

    @Test fun aServerHostIsAllowedAndGrantsStayEmpty() = runTest {
        val urls = mutableListOf<String>()
        val fetcher = HttpFetcher {
            urls += it.url
            HttpResponse(it.url, 200, emptyMap(), "{}")
        }
        val bundle = """globalThis.extension = { async search(q) {
            if (q === "other") await http.get("http://other.lan/");
            await http.get(settings.get("server") + "/System/Info");
            return { items: [{ id: JSON.stringify(grants.domains), type: "video", title: "t", url: "https://example.org/" }] };
        } };"""
        ExtensionRuntime.load(VerifiedExtension(selfHosted(), bundle), fetcher, MemoryStore(), settings = mapOf("server" to "http://NAS:8096")).use {
            assertEquals("[]", it.search("x").items.single().id)
            assertFailsWith<Exception> { it.search("other") }
        }
        assertEquals(listOf("http://nas:8096/System/Info"), urls)
    }

    @Test fun secretsAreReadFromTheDeviceKey() = runTest {
        val lib = testLibrary()
        val m = selfHosted()
        lib.db.settings().put(Setting(extensionSecretKey(m.id, "password"), "pw"))
        lib.db.settings().put(Setting(extensionSettingKey(m.id, "user"), "alice"))
        lib.db.settings().put(Setting(extensionSettingKey(m.id, "password"), "synced"))
        assertEquals(mapOf("user" to "alice", "password" to "pw"), lib.extensions.settings(m))
    }

    @Test fun aSealedSecretReachesTheExtensionOpened() = runTest {
        val lib = testLibrary(secretVault = FakeSecretVault())
        val m = selfHosted()
        lib.set(extensionSecretPref(m.id, "password"), "pw")
        assertEquals(mapOf("password" to "pw"), lib.extensions.settings(m))
    }
}
