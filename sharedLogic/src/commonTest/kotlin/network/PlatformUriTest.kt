package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PlatformUriTest {
    @Test fun splitsTheParts() {
        val u = checkNotNull(parseUri("HTTPS://user@Host.example:8443/a/b%20c?q=1#f"))
        assertEquals("HTTPS", u.scheme)
        assertEquals("user", u.userInfo)
        assertEquals("Host.example", u.host)
        assertEquals(8443, u.port)
        assertEquals("/a/b%20c", u.rawPath)
    }

    @Test fun noPortIsMinusOne() = assertEquals(-1, checkNotNull(parseUri("http://nas/x")).port)

    @Test fun badSyntaxIsNull() = assertNull(parseUri("http://bad host"))

    @Test fun fileUriNamesItsPath() {
        val slashes = fileUriPath("file:///tmp/a%20b.srt").replace('\\', '/')
        // why: Windows prefixes a drive letter ("C:/tmp/...")
        val withoutDrive = if (slashes.getOrNull(1) == ':') slashes.substring(2) else slashes
        assertEquals("/tmp/a b.srt", withoutDrive)
    }

    @Test fun nonFileUriIsRejected() {
        assertFailsWith<IllegalArgumentException> { fileUriPath("http://x/y") }
    }

    @Test fun privateLiterals() {
        listOf("10.0.0.1", "192.168.1.5", "127.0.0.1", "169.254.1.1", "::1", "fd00::5").forEach { assertEquals(true, isPrivateIpLiteral(it), it) }
        listOf("8.8.8.8", "2001:db8::1").forEach { assertEquals(false, isPrivateIpLiteral(it), it) }
    }
}
