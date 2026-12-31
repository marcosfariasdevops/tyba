package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.coroutines.Job
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.IOException
import java.net.ServerSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OutsideTunnelTest {
    private val network = AppNetwork(OkHttpNetworkEngine)

    private fun get(client: OkHttpClient, url: String) = client.newCall(Request.Builder().url(url).build()).execute().use { it.body.string() }

    // why: answers "ok" to anything and records each request line in heads, so a test can see what reached it
    private fun server(heads: MutableList<String> = mutableListOf()): ServerSocket {
        val server = ServerSocket(0)
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    s.use {
                        heads += readHead(s.getInputStream())?.lineSequence()?.first().orEmpty()
                        s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray())
                    }
                }
            }
        }
        return server
    }

    @Test fun `a tunnel that is down blocks the app client but not outsideTunnel`() {
        val origin = server()
        network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        val url = "http://127.0.0.1:${origin.localPort}/"
        assertFailsWith<TunnelDownException> { get(network.okHttp(), url) }
        assertEquals("ok", get(network.okHttpEngine.outsideTunnel, url))
        origin.close()
    }

    @Test fun localOnlyNeverSwitchesToAProxyDuringDispatch() {
        val heads = mutableListOf<String>()
        server(heads).use { proxy ->
            server().use { origin ->
                val client = network.okHttpEngine.client(Route.LOCAL_ONLY)
                val url = "http://127.0.0.1:${origin.localPort}/"
                assertEquals("ok", get(client, url))
                val switching = client.newBuilder().addInterceptor { chain ->
                    network.apply(NetworkSettings(proxy = ProxySetting(ProxyType.HTTP, "127.0.0.1", proxy.localPort)))
                    chain.proceed(chain.request())
                }.build()
                assertEquals("ok", get(switching, url))
                assertTrue(heads.isEmpty())
                assertFailsWith<IOException> { get(client, url) }
                network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
                assertFailsWith<IOException> { get(client, url) }
            }
        }
    }

    @Test fun `the proxy applies outside the tunnel`() {
        val heads = mutableListOf<String>()
        val proxy = server(heads)
        network.apply(NetworkSettings(proxy = ProxySetting(ProxyType.HTTP, "127.0.0.1", proxy.localPort), tunnel = TunnelRoute(null)))
        assertEquals("ok", get(network.okHttpEngine.outsideTunnel, "http://example.invalid/"))
        assertTrue(heads.single().startsWith("GET http://example.invalid/"), heads.toString())
        proxy.close()
    }

    @Test fun `outsideTunnel waits for the stored settings before it connects`() {
        val heads = mutableListOf<String>()
        val origin = server(heads)
        val startup = Job()
        network.startup = startup
        val reply = CompletableFuture.supplyAsync { get(network.okHttpEngine.outsideTunnel, "http://127.0.0.1:${origin.localPort}/") }
        assertFailsWith<TimeoutException> { reply.get(300, TimeUnit.MILLISECONDS) }
        assertTrue(heads.isEmpty(), heads.toString())
        startup.complete()
        assertEquals("ok", reply.get(10, TimeUnit.SECONDS))
        origin.close()
    }

    @Test fun `outsideTunnel fails closed when the stored settings cannot be read`() {
        val heads = mutableListOf<String>()
        val origin = server(heads)
        network.startup = Job().apply { completeExceptionally(IllegalStateException("unreadable")) }
        assertFailsWith<IOException> { get(network.okHttpEngine.outsideTunnel, "http://127.0.0.1:${origin.localPort}/") }
        assertTrue(heads.isEmpty(), heads.toString())
        origin.close()
    }

    @Test fun `no proxy outside the tunnel when only a tunnel is set`() {
        network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        assertNull(network.okHttpEngine.proxyOutsideTunnel())
    }
}
