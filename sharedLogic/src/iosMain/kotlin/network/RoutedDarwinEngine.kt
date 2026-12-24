@file:OptIn(InternalAPI::class, ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.DarwinClientEngineConfig
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.websocket.WebSocketCapability
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.utils.io.InternalAPI
import kotlinx.cinterop.ExperimentalForeignApi
import okio.IOException
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSURLAuthenticationMethodHTTPBasic
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLCredentialPersistence
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.credentialWithUser
import platform.Foundation.setValue
import platform.Foundation.valueForKey
import platform.Network.nw_endpoint_create_host
import platform.Network.nw_proxy_config_create_http_connect
import platform.Network.nw_proxy_config_set_failover_allowed
import platform.Network.nw_proxy_config_set_username_and_password

private const val LOOPBACK = "127.0.0.1"

/**
 * NSURLSession behind the app's route: each request goes to a session that is direct, or that has the proxy [proxyFor] returns for its host, chosen as the
 * request starts. [evict] retires the session in use, whose requests under way end on it.
 */
internal class RoutedDarwinEngine(override val config: HttpClientEngineConfig, private val proxyFor: suspend (host: String) -> ConnectionProxy?, private val onClose: (RoutedDarwinEngine) -> Unit) : HttpClientEngineBase("tyba-darwin") {
    /** A session with its own connections. [starting] counts the requests handed to it that have no response yet. */
    private class Session(val engine: HttpClientEngine, val proxy: ConnectionProxy?) {
        var starting = 0
        var retired = false
    }

    override val supportedCapabilities = setOf(HttpTimeoutCapability, WebSocketCapability)

    private val lock = newLock()
    private var current: Session? = null

    override suspend fun execute(data: HttpRequestData): HttpResponseData {
        val session = start(proxyFor(data.url.host))
        try {
            return session.engine.execute(data)
        } finally {
            lock.withLock {
                session.starting--
                closeIfDone(session)
            }
        }
    }

    private fun start(proxy: ConnectionProxy?): Session = lock.withLock {
        val session = current?.takeIf { it.proxy === proxy } ?: Session(darwin(proxy), proxy).also {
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

private fun darwin(proxy: ConnectionProxy?): HttpClientEngine = Darwin.create {
    configureSession {
        // why: the other platforms' client keeps no cache, and what a source answered must not stay on disk
        setURLCache(null)
        setRequestCachePolicy(NSURLRequestReloadIgnoringLocalCacheData)
        if (proxy != null) goOnlyThrough(proxy)
    }
    if (proxy != null) answerLogin(proxy)
}

private const val PROXIES = "proxyConfigurations"

/** Gives every connection of the session to [proxy], with no direct one when it fails; throws when the session does not take it, so none is made. */
private fun NSURLSessionConfiguration.goOnlyThrough(proxy: ConnectionProxy) {
    val http = nw_proxy_config_create_http_connect(nw_endpoint_create_host(LOOPBACK, proxy.port.toString()), null)
    nw_proxy_config_set_username_and_password(http, proxy.user, proxy.password)
    // why: the default, but the whole guarantee rests on it: a proxy that fails must not leak the request around it
    nw_proxy_config_set_failover_allowed(http, false)
    // why: Kotlin's Foundation leaves this property (iOS 17) out, so it is set by its name, which would end the app where it does not exist
    if (http == null || !respondsToSelector(NSSelectorFromString("setProxyConfigurations:"))) throw IOException("this iOS has no proxy for NSURLSession")
    setValue(listOf(http), forKey = PROXIES)
    if ((valueForKey(PROXIES) as? List<*>)?.size != 1) throw IOException("NSURLSession did not take the proxy")
}

/** Answers the loopback [proxy]'s own login challenge. Every other challenge, a server's certificate first of all, is left to the system. */
private fun DarwinClientEngineConfig.answerLogin(proxy: ConnectionProxy) = handleChallenge { _, _, challenge, done ->
    val space = challenge.protectionSpace
    val ours = space.isProxy() && space.host == LOOPBACK && space.port.toInt() == proxy.port && space.authenticationMethod == NSURLAuthenticationMethodHTTPBasic
    if (ours && challenge.previousFailureCount.toInt() == 0) {
        done(NSURLSessionAuthChallengeUseCredential, NSURLCredential.credentialWithUser(proxy.user, proxy.password, NSURLCredentialPersistence.NSURLCredentialPersistenceNone))
    } else {
        done(NSURLSessionAuthChallengePerformDefaultHandling, challenge.proposedCredential)
    }
}
