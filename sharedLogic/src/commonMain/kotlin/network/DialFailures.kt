package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import okio.IOException
import kotlin.time.ComparableTimeMark
import kotlin.time.TimeSource

private const val MAX_FAILURES = 32

/**
 * Why the last dials of a loopback proxy failed, by target.
 * The HTTP stack in front of the proxy sees only that no connection came, so the request that failed takes the reason from here.
 */
internal class DialFailures(private val time: TimeSource.WithComparableMarks = TimeSource.Monotonic) {
    private class Failure(val reason: IOException, val at: ComparableTimeMark)

    private val lock = newLock()
    private val failures = LinkedHashMap<String, Failure>()

    private fun key(host: String, port: Int) = "${host.removeSurrounding("[", "]").lowercase()}:$port"

    /** Runs [dial] for [host]:[port] and remembers its [IOException]; a success forgets the one before. */
    suspend fun <T> recording(host: String, port: Int, dial: suspend () -> T): T = try {
        dial().also { lock.withLock { failures.remove(key(host, port)) } }
    } catch (e: IOException) {
        lock.withLock {
            failures.remove(key(host, port))
            failures[key(host, port)] = Failure(e, time.markNow())
            while (failures.size > MAX_FAILURES) failures.remove(failures.keys.first())
        }
        throw e
    }

    /** The moment a request starts, for [reason]. */
    fun now(): ComparableTimeMark = time.markNow()

    /** Why the last dial to [host]:[port] failed, when that was not before [since]: a request that did not come this way has no reason here. */
    fun reason(host: String, port: Int, since: ComparableTimeMark): IOException? = lock.withLock { failures[key(host, port)] }?.takeIf { it.at >= since }?.reason
}

/**
 * The IP literals the requests in flight name. A proxy that filters names lets a literal pass, so its client must not turn a name into one:
 * [admits] refuses an address no request asked for (ADR 0004).
 */
internal class NamedLiterals {
    private val lock = newLock()
    private val named = mutableMapOf<IpAddress, Int>()

    private fun address(host: String): IpAddress? = if (isIpLiteral(host)) resolveLiteral(host.removeSurrounding("[", "]")) else null

    /** Runs [request], which is for [host]. */
    suspend fun <T> during(host: String, request: suspend () -> T): T {
        val address = address(host) ?: return request()
        lock.withLock { named[address] = (named[address] ?: 0) + 1 }
        try {
            return request()
        } finally {
            lock.withLock { if (named[address] == 1) named.remove(address) else named[address] = (named[address] ?: 0) - 1 }
        }
    }

    fun admits(host: String): Boolean = address(host)?.let { a -> lock.withLock { a in named } } ?: true
}
