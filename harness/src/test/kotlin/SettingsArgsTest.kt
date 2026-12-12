package io.gitlab.marcosfariasdev.tyba.harness

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.VerifiedExtension
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsArgsTest {
    private val manifest = Manifest(
        "test.secret",
        "Secret",
        "1.0.0",
        "2.0.0",
        listOf("example.org"),
        setOf(Capability.SEARCH),
        audience = Audience.GENERAL,
        settings = listOf(SettingSpec("password", "secret", "Password")),
    )
    private val bundle = """globalThis.extension = { async search(q) { const r = await http.get("https://example.org/s?pw=" + encodeURIComponent(settings.get("password"))); return { items: [{ id: r.body, type: "video", title: q, url: "https://example.org/v" }] }; } };"""
    private val live = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), "v1") }

    @Test fun settingsParseKeyAndValueWithEqualsAndEnv() {
        val parsed = settingsOf(listOf("--setting=a=b=c", "--setting=pw=@env:PW", "--grant=x"), env = { if (it == "PW") "hunter2" else null })
        assertEquals(mapOf("a" to "b=c", "pw" to "hunter2"), parsed)
    }

    @Test fun anUnsetEnvironmentVariableIsAnError() {
        assertFailsWith<IllegalArgumentException> { settingsOf(listOf("--setting=pw=@env:NOPE"), env = { null }) }
    }

    @Test fun redactionCoversUrlEncodedValuesAndHeaders() = runTest {
        val ext = VerifiedExtension(manifest, bundle)
        val rec = record(ext, "search", listOf("q"), live, settings = mapOf("password" to "p w&1"))
        val saved = json.encodeToString(rec)
        assertFalse("p w" in saved || "p+w" in saved || "p%20w" in saved)
        assertTrue("{{secret:password" in saved)
        replay(ext, rec, mapOf("password" to "p w&1"))
        val e = assertFailsWith<ReplayFailure> { replay(ext, rec) }
        assertTrue("password" in e.message.orEmpty())
    }

    @Test fun redactionCoversWhatEncodeUriComponentLeavesUnescaped() = runTest {
        val ext = VerifiedExtension(manifest, bundle)
        val rec = record(ext, "search", listOf("q"), live, settings = mapOf("password" to "hunter2!'(x)~"))
        val saved = json.encodeToString(rec)
        assertFalse("hunter2" in saved)
        replay(ext, rec, mapOf("password" to "hunter2!'(x)~"))
    }

    @Test fun aSecretInTheOutputOrArgumentsIsRedactedToo() = runTest {
        val echo = """globalThis.extension = { async search(q) { return { items: [{ id: settings.get("password"), type: "video", title: q, url: "https://example.org/v" }] }; } };"""
        val ext = VerifiedExtension(manifest, echo)
        val rec = record(ext, "search", listOf("s3cret"), live, settings = mapOf("password" to "s3cret"))
        assertFalse("s3cret" in json.encodeToString(rec))
        replay(ext, rec, mapOf("password" to "s3cret"))
    }

    @Test fun replayAllAppliesASettingOnlyToManifestsThatDeclareIt() = runTest {
        val dir = File(createTempDirectory("ext").toString())
        File(dir, "dist").mkdirs()
        File(dir, "manifest.json").writeText(json.encodeToString(manifest))
        File(dir, "dist/index.js").writeText(bundle)
        val rec = record(VerifiedExtension(manifest, bundle), "search", listOf("q"), live, settings = mapOf("password" to "pw"))
        File(dir, "tests").mkdirs()
        File(dir, "tests/a.json").writeText(json.encodeToString(rec))
        val other = ExtensionDir(File("fixtures/fake-channel"))
        assertEquals(0, replayAll(listOf(ExtensionDir(dir), other), mapOf("password" to "pw")))
        assertEquals(1, replayAll(listOf(ExtensionDir(dir)), emptyMap()))
        assertFailsWith<IllegalArgumentException> { replayAll(listOf(other), mapOf("password" to "pw")) }
    }
}
