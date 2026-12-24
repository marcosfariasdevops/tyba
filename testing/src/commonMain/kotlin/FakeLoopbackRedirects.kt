package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import kotlin.concurrent.Volatile

/**
 * [LoopbackRedirects] that bind no socket: each receiver answers what [answer] gives, as if the browser had come back. With a [window] the pages open
 * there, else in the browser. Records the ports opened and the pages shown.
 */
public class FakeLoopbackRedirects(private val window: Boolean = false, private val answer: suspend () -> String? = { null }) : LoopbackRedirects {
    /** The ports asked for, in order. */
    public val opened: MutableList<Int> = copyOnWriteList()

    /** The pages opened in the platform's window, in order. */
    public val shown: MutableList<String> = copyOnWriteList()

    override fun open(port: Int): LoopbackRedirect {
        opened += port
        return Answered(port)
    }

    private inner class Answered(override val port: Int) : LoopbackRedirect {
        @Volatile override var isClosed: Boolean = false
            private set

        override fun show(page: String): Boolean {
            if (window) shown += page
            return window
        }

        override suspend fun await(timeoutMillis: Long): String? = answer().also { isClosed = true }

        override fun close() {
            isClosed = true
        }
    }
}
