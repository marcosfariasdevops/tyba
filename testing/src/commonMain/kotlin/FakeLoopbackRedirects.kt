package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import kotlin.concurrent.Volatile

/** [LoopbackRedirects] that bind no socket: each receiver answers [redirect] at once, as if the browser had come back. Records the ports opened. */
public class FakeLoopbackRedirects(private val redirect: String? = null) : LoopbackRedirects {
    /** The ports asked for, in order. */
    public val opened: MutableList<Int> = copyOnWriteList()

    override fun open(port: Int): LoopbackRedirect {
        opened += port
        return Answered(port, redirect)
    }
}

private class Answered(override val port: Int, private val redirect: String?) : LoopbackRedirect {
    @Volatile override var isClosed: Boolean = false
        private set

    override suspend fun await(timeoutMillis: Long): String? {
        isClosed = true
        return redirect
    }

    override fun close() {
        isClosed = true
    }
}
