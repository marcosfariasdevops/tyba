package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import java.util.Collections
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals

class WebViewInterceptConcurrencyTest {
    private val policy = WebViewPolicy("test.ext", listOf("example.org"))

    @Test fun concurrentCapturesNeverOvershootTheEntryCap() {
        repeat(10) {
            val intercepted = Collections.synchronizedList(mutableListOf<InterceptedRequest>())
            val start = CountDownLatch(1)
            val workers = (0 until 8).map { worker ->
                thread(start = false, name = "webview-capture-$worker") {
                    start.await()
                    repeat(120) { index ->
                        appendInterceptedRequest(intercepted, policy, listOf(".m3u8"), "https://cdn.example.org/$worker-$index.m3u8", "GET") {
                            mapOf("X-Worker" to "$worker")
                        }
                    }
                }
            }
            workers.forEach { it.start() }
            start.countDown()
            workers.forEach { it.join() }
            assertEquals(MAX_WEBVIEW_INTERCEPTED, intercepted.size)
        }
    }
}
