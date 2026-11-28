package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class ClosingMpv : MpvPort {
    private val props = ConcurrentHashMap<String, String>()
    val calls = AtomicInteger()
    val afterClose = AtomicInteger()

    @Volatile private var closed = false
    private fun touch() {
        calls.incrementAndGet()
        if (closed) afterClose.incrementAndGet()
    }
    override fun get(name: String): String? {
        touch()
        return props[name]
    }
    override fun set(name: String, value: String) {
        touch()
        props[name] = value
    }
    override fun command(c: String) {
        touch()
    }
    override fun load(path: String) {
        touch()
        props["path"] = path
    }
    override fun stop() {
        touch()
        props.remove("path")
    }
    override fun close() {
        touch()
        closed = true
    }
}

class MpvReleaseTest {
    private fun threadedScope(dispatcher: CoroutineDispatcher = Dispatchers.Default) = CoroutineScope(dispatcher)

    @Test fun noPortCallAfterRelease() {
        val mpv = ClosingMpv()
        val scope = threadedScope()
        try {
            val e = MpvEngine(scope, mpv, autoPoll = true, fetch = { _, _, _ -> null })
            e.load(MediaSource("https://x/v.mp4", StreamKind.PROGRESSIVE, title = "t"))
            Thread.sleep(600)
            val before = mpv.calls.get()
            e.release()
            Thread.sleep(1000)
            assertTrue(before > 0)
            assertEquals(0, mpv.afterClose.get())
        } finally {
            scope.cancel()
        }
    }
}
