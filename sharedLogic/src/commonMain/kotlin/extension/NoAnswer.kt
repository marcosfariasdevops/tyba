package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelDownException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException

/** A call to an extension that did not end in its time. */
public class ExtensionTimedOut(message: String) : ExtensionRejected(message)

/**
 * Whether this failure is a wait that ended with no answer: a timeout of the connection, the request or the whole call, or a tunnel that did not
 * come up. A source that refuses, or that cannot be reached at once, is not one: it costs a round no time.
 */
internal fun Throwable.isNoAnswer(): Boolean = generateSequence(this) { it.cause?.takeIf { c -> c !== it } }.take(16).any { t ->
    t.waitedInVain() || t.suppressedExceptions.any { it.waitedInVain() }
}

private fun Throwable.waitedInVain(): Boolean = when (this) {
    is ExtensionTimedOut, is SocketTimeoutException, is ConnectTimeoutException, is HttpRequestTimeoutException, is TunnelDownException -> true
    is BuiltInFailure -> noAnswer
    else -> false
}
