package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import okio.IOException

/**
 * A loopback proxy that [make] opens again when the system took the last one's socket, as iOS does to a suspended app. The new one has
 * another port and password, so a client reads [address] anew, or takes all it needs from one [current].
 */
internal class ReopenedProxy(private val make: () -> ConnectionProxy) : LoopbackProxy {
    private val lock = newLock()
    private var proxy: ConnectionProxy? = null
    private var closed = false

    /** The proxy that takes clients now. Throws [IOException] after [close]. */
    fun current(): ConnectionProxy = lock.withLock {
        if (closed) throw IOException("The loopback proxy is closed")
        proxy?.takeIf { it.open } ?: make().also { proxy = it }
    }

    override val port: Int get() = current().port
    override val user: String get() = current().user
    override val password: String get() = current().password

    override fun address(): String = current().address()

    override fun authorization(): String = current().authorization()

    override fun close() {
        lock.withLock {
            closed = true
            proxy?.close()
        }
    }
}
