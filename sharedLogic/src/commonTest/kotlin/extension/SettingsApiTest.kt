package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingOption
import io.gitlab.marcosfariasdev.tyba.extensionapi.SettingSpec
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SettingsApiTest {
    private val bundle = """globalThis.extension = { async search(q) { return { items: [{ id: String(settings.get(q)), type: "video", title: "t", url: "https://example.org/" }] }; } };"""
    private val none = HttpFetcher { error("no network") }

    private suspend fun picked(key: String, settings: Map<String, String>): String {
        val m = manifest().copy(settings = listOf(SettingSpec("region", "region")))
        return ExtensionRuntime.load(VerifiedExtension(m, bundle), none, MemoryStore(), settings = settings).use { it.search(key).items.single().id }
    }

    @Test fun readsDeclaredSettingsOnly() = runTest {
        assertEquals("BR", picked("region", mapOf("region" to "BR", "other" to "x")))
        assertEquals("null", picked("other", mapOf("region" to "BR", "other" to "x")))
        assertEquals("null", picked("region", emptyMap()))
    }

    @Test fun anUnsetChoiceReadsItsDefault() = runTest {
        val m = manifest().copy(settings = listOf(SettingSpec("q", "choice", "Quality", options = listOf(SettingOption("hd", "HD"), SettingOption("sd", "SD")), default = "sd")))
        suspend fun read(s: Map<String, String>) = ExtensionRuntime.load(VerifiedExtension(m, bundle), none, MemoryStore(), settings = s).use { it.search("q").items.single().id }
        assertEquals("sd", read(emptyMap()))
        assertEquals("hd", read(mapOf("q" to "hd")))
    }

    @Test fun badSettingKeysAreRefused() {
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest().copy(settings = listOf(SettingSpec("Bad-Key", "region")))) }
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest().copy(settings = listOf(SettingSpec("a", "region"), SettingSpec("a", "region")))) }
    }
}
