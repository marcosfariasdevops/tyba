package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.kotest.property.Arb
import io.kotest.property.arbitrary.Codepoint
import io.kotest.property.arbitrary.az
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import io.ktor.http.Url
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BridgePropertyTest {
    private val bytes = Arb.byteArray(Arb.int(0..400), Arb.byte())

    @Test fun anIndexParsesBackFromItsJson() = runTest {
        checkAll(props(), Arb.string(), Arb.list(Arb.string(), 0..4)) { key, texts ->
            val index = RepoIndex(key, texts.map { IndexEntry(it, it, it, it, it, it) })
            assertEquals(index, parseIndex(lenientJson.encodeToString(index)))
        }
    }

    @Test fun aRateLimitParsesBackFromItsStoredText() = runTest {
        checkAll(props(), Arb.int(1..Int.MAX_VALUE)) { n ->
            for (limit in listOf(RateLimit.Auto, RateLimit.Off, RateLimit.Fixed(n))) assertEquals(limit, RateLimit.parse(limit.encode()))
        }
        checkAll(props(), Arb.string()) { RateLimit.parse(it) }
    }

    @Test fun aSignatureHoldsOnlyForTheBytesItSigned() = runTest {
        val keys = Keys()
        val m = lenientJson.encodeToString(manifest()).encodeToByteArray()
        checkAll(props(50), Arb.string(1..200)) { js ->
            val bundle = js.encodeToByteArray()
            val sig = keys.sign(m, bundle)
            assertEquals(js, verifyExtension(keys.public, m, bundle, sig).code)
            assertFailsWith<ExtensionRejected> { verifyExtension(keys.public, m, bundle + 0, sig) }
            assertFailsWith<ExtensionRejected> { verifyExtension(keys.public, m + 0, bundle, sig) }
            assertFailsWith<ExtensionRejected> { verifyExtension(Keys().public, m, bundle, sig) }
        }
    }

    @Test fun aMangledSignatureOrKeyIsRejectedNotThrown() = runTest {
        checkAll(props(), bytes, Arb.string()) { raw, text ->
            assertFailsWith<ExtensionRejected> { verifyExtension(ByteArray(32), raw, raw, text) }
            assertFailsWith<ExtensionRejected> { verifyExtension(ByteArray(32), raw, raw, Base64.encode(raw)) }
            runCatching { decodeKey(text) }.exceptionOrNull()?.let { assertTrue(it is IllegalArgumentException || it is ExtensionRejected) }
        }
    }

    @Test fun anyBytesAreRejectedAsAnExtensionNotThrown() = runTest {
        checkAll(props(), bytes, bytes) { a, b ->
            runCatching { parseUnsignedExtension(a, b) }.exceptionOrNull()?.let { assertTrue(it is ExtensionRejected, "${it::class}: ${it.message}") }
            runCatching { readExtensionArchive(a) }.exceptionOrNull()?.let { assertTrue(it is ExtensionRejected, "${it::class}: ${it.message}") }
        }
    }

    @Test fun aHostIsAllowedOnlyUnderADomainTheManifestListed() = runTest {
        val label = Arb.string(1..10, Codepoint.az())
        checkAll(props(), label, label) { domain, other ->
            val domains = listOf("$domain.example")
            assertTrue(isAllowed(Url("https://$domain.example/x"), domains))
            assertTrue(isAllowed(Url("http://$other.$domain.example/x"), domains))
            assertFalse(isAllowed(Url("https://$other$domain.example/x"), domains) && other.isNotEmpty())
            assertFalse(isAllowed(Url("ftp://$domain.example/x"), domains))
            assertFalse(isAllowed(Url("https://$domain.example.$other.test/x"), domains))
        }
    }
}
