@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlinx.cinterop.ExperimentalForeignApi
import okio.IOException
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSURLAuthenticationChallenge
import platform.Foundation.NSURLAuthenticationMethodHTTPBasic
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLCredentialPersistence
import platform.Foundation.credentialWithUser
import platform.Foundation.setValue
import platform.Foundation.valueForKey
import platform.Network.nw_endpoint_create_host
import platform.Network.nw_proxy_config_create_http_connect
import platform.Network.nw_proxy_config_set_failover_allowed
import platform.Network.nw_proxy_config_set_username_and_password
import platform.darwin.NSObject

private const val LOOPBACK = "127.0.0.1"
private const val PROXIES = "proxyConfigurations"

/**
 * Gives every connection of an NSURLSessionConfiguration or a WKWebsiteDataStore to the loopback proxy on [port], with no direct one when it fails; throws
 * when the receiver does not take it, so none is made. Apple's frameworks still connect to this device's own addresses past it, so the caller refuses those.
 */
public fun NSObject.goOnlyThrough(port: Int, user: String, password: String) {
    val http = nw_proxy_config_create_http_connect(nw_endpoint_create_host(LOOPBACK, port.toString()), null)
    nw_proxy_config_set_username_and_password(http, user, password)
    // why: the default, but the whole guarantee rests on it: a proxy that fails must not leak the request around it
    nw_proxy_config_set_failover_allowed(http, false)
    // why: Kotlin's Foundation leaves this property (iOS 17) out, so it is set by its name, which would end the app where it does not exist
    if (http == null || !respondsToSelector(NSSelectorFromString("setProxyConfigurations:"))) throw IOException("this iOS takes no proxy here")
    setValue(listOf(http), forKey = PROXIES)
    if ((valueForKey(PROXIES) as? List<*>)?.size != 1) throw IOException("iOS did not take the proxy")
}

/** The login for [challenge] when it is the loopback proxy on [port] that asks, and for the first time; null for any other challenge. */
public fun proxyLogin(challenge: NSURLAuthenticationChallenge, port: Int, user: String, password: String): NSURLCredential? {
    val space = challenge.protectionSpace
    val ours = space.isProxy() && space.host == LOOPBACK && space.port.toInt() == port && space.authenticationMethod == NSURLAuthenticationMethodHTTPBasic
    if (!ours || challenge.previousFailureCount.toInt() != 0) return null
    return NSURLCredential.credentialWithUser(user, password, NSURLCredentialPersistence.NSURLCredentialPersistenceNone)
}
