package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlinx.coroutines.test.runTest
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ApiV13Test {
    private val fixtureIcon = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAAcElEQVR42mNgwAU6q/9TFRMFqG0pSY6hl+VYHUFvyzEcMbIdMFCWwx0x6gASFIPAgDsABgbcAVRzBCUOoIpDqOEAihxCTQeQ5RBaOIAkhwxLB4y8RDgyC6KRWRmNtgeGX7twtFk+eLpmg6JzOkDdcwAms0lpqDCpCwAAAABJRU5ErkJggg=="
    private val sig = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A)
    private fun png(extra: Int) = Base64.Default.encode(sig + ByteArray(extra))
    private fun iconOf(s: String?) = manifest().copy(icon = s).iconBytes()

    private val code = """
    const item = (id) => ({ id, type: "video", title: id, url: "https://example.org/" + id });
    globalThis.extension = {
      detail(id) {
        if (id === "none") return { item: item(id) };
        return { item: item(id), likes: 42, related: [item("r1"), item("r2")], chapters: [{ title: "a", startSeconds: 0, thumbnail: "https://example.org/a.jpg" }, { title: "b", startSeconds: 9 }] };
      },
    };
    """

    @Test fun apiVersionGate() {
        requireLoadable(manifest(minApi = "1.4.0"))
        requireLoadable(manifest(minApi = "1.3.0"))
        requireLoadable(manifest(minApi = "1.2.0"))
        requireLoadable(manifest(minApi = "1.0.0"))
        assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.99.0")) }
    }

    @Test fun iconBytes() {
        assertContentEquals(sig, iconOf(fixtureIcon)!!.copyOf(8))
        assertContentEquals(sig + ByteArray(3), iconOf("data:image/png;base64," + png(3)))
        assertNull(iconOf(null))
        assertNull(iconOf("https://example.org/i.png"))
        assertNull(iconOf("data:image/svg+xml;base64,PHN2Zz4="))
        assertNull(iconOf("data:image/png;base64,!!!"))
        assertNull(iconOf("data:image/png;base64,"))
        assertNull(iconOf("data:image/png;base64," + Base64.Default.encode(ByteArray(20) { 1 })))
        assertNull(iconOf("data:image/png;base64," + png(MAX_ICON_BYTES + 1 - sig.size)))
        assertNotNull(iconOf("data:image/png;base64," + png(MAX_ICON_BYTES - sig.size)))
    }

    @Test fun manifestJson() {
        val base = """{"id":"a","name":"A","version":"1","minApi":"1.3.0","domains":[],"capabilities":[]"""
        assertEquals(fixtureIcon, lenientJson.decodeFromString<io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest>(base + ""","icon":"$fixtureIcon"}""").icon)
        assertNull(lenientJson.decodeFromString<io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest>("$base}").icon)
    }

    @Test fun detailRelated() = runTest {
        ExtensionRuntime.load(VerifiedExtension(manifest(minApi = "1.3.0"), code), { error("no http") }, MemoryStore()).use {
            assertEquals(listOf("r1", "r2"), it.detail("x").related.map { r -> r.id })
            assertEquals(emptyList(), it.detail("none").related)
            assertEquals(42, it.detail("x").likes)
            assertNull(it.detail("none").likes)
            assertEquals(listOf("https://example.org/a.jpg", null), it.detail("x").chapters.map { c -> c.thumbnail })
        }
    }
}
