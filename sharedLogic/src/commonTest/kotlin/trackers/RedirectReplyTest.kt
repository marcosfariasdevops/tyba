package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RedirectReplyTest {
    @Test fun `a callback with a query finishes with the callback url`() {
        val reply = redirectReply("GET /callback?code=c&state=s HTTP/1.1", 4000)!!
        assertEquals(200, reply.status)
        assertEquals("http://localhost:4000/callback?code=c&state=s", reply.url)
    }

    @Test fun `a token with a query finishes with a fragment url`() {
        assertEquals("http://localhost:4000/callback#access_token=t", redirectReply("GET /token?access_token=t HTTP/1.1", 4000)!!.url)
    }

    @Test fun `a callback without a query serves the fragment page and does not finish`() {
        val reply = redirectReply("GET /callback HTTP/1.1", 4000)!!
        assertEquals(200, reply.status)
        assertNull(reply.url)
        assertTrue("location.hash" in reply.html)
    }

    @Test fun `an empty token is a bad request and any other path is not found`() {
        assertEquals(400, redirectReply("GET /token HTTP/1.1", 1)!!.status)
        assertEquals(404, redirectReply("GET /other HTTP/1.1", 1)!!.status)
    }

    @Test fun `a line with no target has no reply`() {
        assertNull(redirectReply("GET", 1))
    }

    @Test fun `the response carries its status line and the body length in bytes`() {
        val text = RedirectReply(404, "Not found").toBytes().decodeToString()
        assertTrue(text.startsWith("HTTP/1.1 404 Not Found\r\n"))
        assertTrue("Content-Length: 9\r\n" in text)
        assertTrue(text.endsWith("\r\n\r\nNot found"))
    }
}
