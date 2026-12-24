package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import java.io.File
import java.net.URI
import java.net.URISyntaxException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The URI parser of iOS against `java.net.URI`, which the allowlists and the proxy were written for: it may refuse more, never read a part differently. */
class StrictUriTest {
    private val accepted = listOf(
        "HTTPS://user@Host.example:8443/a/b%20c?q=1#f",
        "http://nas/x",
        "http://nas:/x",
        "https://a.example",
        "https://a.example?q",
        "https://a.example/a//b;c=1,2",
        "https://user:p%40ss@a.example/",
        "https://[2001:db8::1]:8080/x",
        "https://192.168.1.5/x",
        "https://a.example./x",
        "https://a.example/caf\u00e9",
        "file:///tmp/a%20b.srt",
        "mailto:a@b.example",
        "/only/a/path",
        "",
    )

    // why: each of these has fooled a parser into another host, or holds what a URI may not
    private val hostile = listOf(
        "http://bad host",
        "https://a.example\\@evil.example/",
        "https://evil.example#@a.example/",
        "https://a.example@evil.example/",
        "https://a.example:80@evil.example/",
        "https://a@b@evil.example/",
        "https://a_b.example/",
        "https://-a.example/",
        "https://a..example/",
        "https://1.2.3.4.5/",
        "https://1.2.3/",
        "https://256.1.1.1/",
        "https://0x7f.1/",
        "https://[::1/",
        "https://[::1]x/",
        "https://a.example:99999999999/",
        "https://a.example:8a/",
        "https://a.example/%zz",
        "https://a.example/%2",
        "https://a.example/a b",
        "https://a.example/a|b",
        "https://a.example/\u0000",
        "https://%61.example/",
        "https:///x",
        "https://",
        "https:",
        "1https://a.example/",
        "://a.example/",
        "//a.example/x",
    )

    private fun java(input: String): URI? = try {
        URI(input)
    } catch (_: URISyntaxException) {
        null
    }

    private fun assertSameParts(input: String, ours: ParsedUri) {
        val theirs = assertNotNull(java(input), "java.net.URI refuses $input")
        assertEquals(listOf(theirs.scheme, theirs.userInfo, theirs.host, theirs.port, theirs.rawPath, theirs.rawQuery), listOf(ours.scheme, ours.userInfo, ours.host, ours.port, ours.rawPath, ours.rawQuery), input)
    }

    @Test fun readsAUriAsJavaDoes() = accepted.forEach { assertSameParts(it, assertNotNull(parseStrictUri(it), it)) }

    @Test fun neverReadsAHostileUriDifferently() = hostile.forEach { input -> parseStrictUri(input)?.let { assertSameParts(input, it) } }

    @Test fun readsAFilePathAsJavaDoes() = listOf("file:/tmp/a%20b.srt", "file:///tmp/caf%C3%A9/", "file:///").forEach { assertEquals(File(URI(it)).path.replace('\\', '/').substringAfter(':'), strictFileUriPath(it), it) }

    @Test fun refusesWhatIsNoLocalFile() = listOf("http://x/y", "file://host/x", "file:x", "file:/x?q", "file:/x#f", "file:/%zz").forEach { assertFailsWith<IllegalArgumentException>(it) { strictFileUriPath(it) } }

    @Test fun normalisesAnHttpsUrlAsOkHttpDoes() = listOf("https://A.example", "https://a.example:443/x?q#f", " https://a.example:8443/x ", "https://user@a.example/").forEach { assertEquals(assertNotNull(httpsUrlOrNull(it), it), strictHttpsUrlOrNull(it), it) }

    @Test fun refusesAnUrlOkHttpWouldRepair() = listOf("http://a.example/", "https:/a.example", "https://a.example/../x", "https://a.example/%2e%2E/x", "https://a.example\\x", "https://a.example:0/", "https://a.example:65536/").forEach { assertNull(strictHttpsUrlOrNull(it), it) }
}
