package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class BlockSwitchTest {
    private val servers = mutableListOf<ServerSocket>()

    @AfterTest fun close() = servers.forEach { it.close() }

    /** An HTTP server that answers the scripted [codes] in order, then 200. */
    private fun server(vararg codes: Int): ServerSocket {
        val queue = ArrayDeque(codes.toList())
        return ServerSocket(0).also { s ->
            servers += s
            thread(isDaemon = true) {
                while (!s.isClosed) {
                    val c = runCatching { s.accept() }.getOrNull() ?: break
                    c.use {
                        readHead(c.getInputStream())
                        val code = synchronized(queue) { queue.removeFirstOrNull() } ?: 200
                        c.getOutputStream().write("HTTP/1.1 $code X\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    }
                }
            }
        }
    }

    private fun client(canSwitch: Boolean = true, switched: AtomicInteger) =
        OkHttpClient.Builder().addInterceptor(BlockSwitch({ canSwitch }, { switched.incrementAndGet() })).build()

    private fun codes(c: OkHttpClient, url: String, n: Int) = List(n) { c.newCall(Request.Builder().url(url).build()).execute().use { it.code } }

    @Test fun `three refusals in a row switch once and the call is retried`() {
        val s = server(429, 429, 429)
        val switched = AtomicInteger()
        assertEquals(listOf(429, 429, 200), codes(client(switched = switched), "http://127.0.0.1:${s.localPort}/", 3))
        assertEquals(1, switched.get())
    }

    @Test fun `a success in between resets the count`() {
        val s = server(429, 200, 429, 429)
        val switched = AtomicInteger()
        assertEquals(listOf(429, 200, 429, 429), codes(client(switched = switched), "http://127.0.0.1:${s.localPort}/", 4))
        assertEquals(0, switched.get())
    }

    @Test fun `403 counts and 503 does not`() {
        val s = server(403, 403, 403)
        val switched = AtomicInteger()
        codes(client(switched = switched), "http://127.0.0.1:${s.localPort}/", 3)
        assertEquals(1, switched.get())
        val t = server(503, 503, 503, 503)
        codes(client(switched = switched), "http://127.0.0.1:${t.localPort}/", 4)
        assertEquals(1, switched.get())
    }

    @Test fun `each host has its own count`() {
        val s = server(429, 429, 429, 429)
        val switched = AtomicInteger()
        val c = client(switched = switched)
        c.newCall(Request.Builder().url("http://127.0.0.1:${s.localPort}/").build()).execute().close()
        c.newCall(Request.Builder().url("http://localhost:${s.localPort}/").build()).execute().close()
        c.newCall(Request.Builder().url("http://127.0.0.1:${s.localPort}/").build()).execute().close()
        c.newCall(Request.Builder().url("http://localhost:${s.localPort}/").build()).execute().close()
        assertEquals(0, switched.get())
    }

    @Test fun `nothing is retried when switching is not allowed`() {
        val s = server(429, 429, 429)
        val switched = AtomicInteger()
        assertEquals(listOf(429, 429, 429, 200), codes(client(canSwitch = false, switched = switched), "http://127.0.0.1:${s.localPort}/", 4))
        assertEquals(0, switched.get())
    }
}
