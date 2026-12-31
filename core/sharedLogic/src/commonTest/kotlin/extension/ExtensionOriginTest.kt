package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.ExtensionOrigin
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import kotlinx.serialization.decodeFromString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExtensionOriginTest {
    private fun manifest(origin: String?) = """{"id":"e","name":"E","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["a.example"],"capabilities":[]${origin?.let { ""","origin":$it""" } ?: ""}}"""

    private val url = "https://github.com/keiyoushi/extensions-source/tree/abc/src/en/x"

    @Test fun nameAndUrlAreRead() {
        val o = """{"kind":"mihon","repo":"keiyoushi/extensions-source","commit":"abc","path":"src/en/x","theme":"madara","upstreamName":"X","name":"Mihon","url":"$url"}"""
        assertEquals(ExtensionOrigin("Mihon", url), lenientJson.decodeFromString<Manifest>(manifest(o)).origin)
    }

    @Test fun urlIsOptional() {
        assertEquals(ExtensionOrigin("Mihon", null), lenientJson.decodeFromString<Manifest>(manifest("""{"name":"Mihon"}""")).origin)
    }

    @Test fun noOriginIsNull() {
        assertNull(lenientJson.decodeFromString<Manifest>(manifest(null)).origin)
    }

    @Test fun anOriginWithoutANameStillLoadsAndShowsNothing() {
        val text = manifest("""{"kind":"mihon","repo":"r","commit":"abc","path":"p"}""")
        val parsed = parseUnsignedExtension(text.encodeToByteArray(), "x".encodeToByteArray())
        assertEquals("", parsed.manifest.origin?.name)
        assertTrue(parsed.manifest.origin?.name.isNullOrBlank())
    }

    @Test fun theIndexKeepsAnEntryOrigin() {
        val entry = """{"id":"a","name":"A","version":"1","manifest":"m","bundle":"b","signature":"s"""
        val idx = parseIndex("""{"publicKey":"k","extensions":[$entry","origin":{"name":"Mihon","url":"$url"}},$entry"}]}""")
        assertEquals(ExtensionOrigin("Mihon", url), idx.extensions[0].origin)
        assertNull(idx.extensions[1].origin)
    }

    @Test fun aMalformedOriginIsDroppedNotTheEntry() {
        val entry = """{"id":"a","name":"A","version":"1","manifest":"m","bundle":"b","signature":"s"""
        val idx = parseIndex("""{"publicKey":"k","extensions":[$entry","origin":"mihon"},$entry","origin":{"name":["x"]}}]}""")
        assertEquals(2, idx.extensions.size)
        assertNull(idx.extensions[0].origin)
        assertNull(idx.extensions[1].origin)
        assertNull(lenientJson.decodeFromString<Manifest>(manifest("[1]")).origin)
    }
}
