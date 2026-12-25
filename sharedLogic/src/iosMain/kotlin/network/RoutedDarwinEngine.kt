@file:OptIn(InternalAPI::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.ChallengeHandler
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.KtorNSURLSessionDelegate
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.websocket.WebSocketCapability
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.utils.io.InternalAPI
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.NSURLSessionConfiguration

/**
 * NSURLSession behind the app's route: each request goes to a session that is direct, or that has the proxy [proxyFor] returns for its host, chosen as the
 * request starts. [evict] retires the session in use, whose requests under way end on it.
 */
internal class RoutedDarwinEngine(override val config: HttpClientEngineConfig, private val proxyFor: suspend (host: String) -> ConnectionProxy?, private val onClose: (RoutedDarwinEngine) -> Unit) : HttpClientEngineBase("tyba-darwin") {
    /** A session with its own connections. [starting] counts the requests handed to it that have no response yet. */
    private class Session(val proxy: ConnectionProxy?) {
        private val delegate = KtorNSURLSessionDelegate(proxy?.let(::answeringLogin))
        val bodies = BoundedBodies(delegate)
        private val native = NSURLSession.sessionWithConfiguration(configuration(proxy), bodies, delegateQueue = null)
        val engine: HttpClientEngine = Darwin.create {
            usePreconfiguredSession(native, delegate)
            configureRequest { bodies.unmark(this) }
        }
        var starting = 0
        var retired = false
    }

    override val supportedCapabilities = setOf(HttpTimeoutCapability, WebSocketCapability)

    private val lock = newLock()
    private var current: Session? = null

    override suspend fun execute(data: HttpRequestData): HttpResponseData {
        val session = start(proxyFor(data.url.host))
        try {
            return session.bodies.bounded(data, session.engine::execute)
        } finally {
            lock.withLock {
                session.starting--
                closeIfDone(session)
            }
        }
    }

    private fun start(proxy: ConnectionProxy?): Session = lock.withLock {
        val session = current?.takeIf { it.proxy === proxy } ?: Session(proxy).also {
            retire()
            current = it
        }
        session.also { it.starting++ }
    }

    /** Ends the idle connections of this client; its next request opens new ones. */
    fun evict() = lock.withLock { retire() }

    private fun retire() {
        val session = current ?: return
        current = null
        session.retired = true
        closeIfDone(session)
    }

    // why: a closed session takes no new task, and one that is between the choice of its session and its start would fail as cancelled
    private fun closeIfDone(session: Session) {
        if (session.retired && session.starting == 0) session.engine.close()
    }

    override fun close() {
        super.close()
        evict()
        onClose(this)
    }

    class Factory(private val proxyFor: suspend (host: String) -> ConnectionProxy?, private val onOpen: (RoutedDarwinEngine) -> Unit, private val onClose: (RoutedDarwinEngine) -> Unit) : HttpClientEngineFactory<HttpClientEngineConfig> {
        override fun create(block: HttpClientEngineConfig.() -> Unit): HttpClientEngine = RoutedDarwinEngine(HttpClientEngineConfig().apply(block), proxyFor, onClose).also(onOpen)
    }
}

private fun configuration(proxy: ConnectionProxy?): NSURLSessionConfiguration = NSURLSessionConfiguration.defaultSessionConfiguration().apply {
    // why: the other platforms' client keeps neither cookies nor a cache, and what a source answered must not stay on disk
    setHTTPCookieStorage(null)
    setURLCache(null)
    setRequestCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
    if (proxy != null) goOnlyThrough(proxy.port, proxy.user, proxy.password)
}

/** Answers the loopback [proxy]'s own login challenge. Every other challenge, a server's certificate first of all, is left to the system. */
private fun answeringLogin(proxy: ConnectionProxy): ChallengeHandler = { _, _, challenge, done ->
    val login = proxyLogin(challenge, proxy.port, proxy.user, proxy.password)
    if (login != null) {
        done(NSURLSessionAuthChallengeUseCredential, login)
    } else {
        done(NSURLSessionAuthChallengePerformDefaultHandling, challenge.proposedCredential)
    }
}
