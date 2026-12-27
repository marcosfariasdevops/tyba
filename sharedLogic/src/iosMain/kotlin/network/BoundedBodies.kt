@file:OptIn(ExperimentalForeignApi::class, InternalAPI::class, NativeRuntimeApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.ktor.client.engine.darwin.KtorNSURLSessionDelegate
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.headers
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURLAuthenticationChallenge
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLProtocol
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionAuthChallengeDisposition
import platform.Foundation.NSURLSessionDataDelegateProtocol
import platform.Foundation.NSURLSessionDataTask
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSURLSessionWebSocketCloseCode
import platform.Foundation.NSURLSessionWebSocketDelegateProtocol
import platform.Foundation.NSURLSessionWebSocketTask
import platform.Foundation.setValue
import platform.Foundation.valueForHTTPHeaderField
import platform.darwin.NSObject
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

/** Carries the number of a request from Ktor to its NSURLSession task. [unmark] takes it off, so it never leaves the app. */
private const val MARK = "X-Tyba-Request"

/** How much arrives between two collections. */
private const val COLLECT_BYTES = 32L * 1024 * 1024

/**
 * The delegate of a session whose bodies wait for their readers: it hands everything to [ktor], which keeps what arrives in memory without a limit, and
 * suspends a task whose reader is behind.
 */
internal class BoundedBodies(private val ktor: KtorNSURLSessionDelegate) :
    NSObject(),
    NSURLSessionDataDelegateProtocol,
    NSURLSessionWebSocketDelegateProtocol {
    private val lock = newLock()
    private val pressures = mutableMapOf<String, BodyPressure>()
    private var requests = 0L
    private var sinceCollected = 0L

    /** Runs [request] with [execute], and gives its response a body that makes the task wait. */
    suspend fun bounded(request: HttpRequestData, execute: suspend (HttpRequestData) -> HttpResponseData): HttpResponseData {
        val pressure = BodyPressure()
        val number = lock.withLock { (++requests).toString().also { pressures[it] = pressure } }
        val marked = headers {
            appendAll(request.headers)
            append(MARK, number)
        }
        var answered = false
        val response = try {
            execute(HttpRequestData(request.url, request.method, marked, request.body, request.executionContext, request.attributes)).also { answered = true }
        } finally {
            // why: one that never became a task has no end that would tell
            if (!answered) forget(number)
        }
        val body = response.body as? ByteReadChannel ?: return response
        return HttpResponseData(response.statusCode, response.requestTime, response.headers, response.version, body.under(pressure, response.callContext), response.callContext)
    }

    /** Moves the number of [request] from its headers to where only this process sees it. */
    fun unmark(request: NSMutableURLRequest) {
        val number = request.valueForHTTPHeaderField(MARK) ?: return
        request.setValue(null, forHTTPHeaderField = MARK)
        NSURLProtocol.setProperty(number, forKey = MARK, inRequest = request)
    }

    private fun numberOf(task: NSURLSessionTask) = task.originalRequest?.let { NSURLProtocol.propertyForKey(MARK, inRequest = it) } as? String

    private fun forget(number: String) = lock.withLock { pressures.remove(number) }

    override fun URLSession(session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveData: NSData) {
        val bytes = didReceiveData.length.toLong()
        numberOf(dataTask)?.let { number -> lock.withLock { pressures[number] } }?.came(bytes, pause = { dataTask.suspend() }, resume = { dataTask.resume() })
        ktor.URLSession(session, dataTask = dataTask, didReceiveData = didReceiveData)
        collectSometimes(bytes)
    }

    // why: Kotlin frees the data once it collects the small object that stands for it, and does not count what the data takes
    private fun collectSometimes(bytes: Long) {
        val due = lock.withLock {
            sinceCollected += bytes
            (sinceCollected >= COLLECT_BYTES).also { if (it) sinceCollected = 0 }
        }
        if (due) GC.schedule()
    }

    override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) {
        numberOf(task)?.let(::forget)
        ktor.URLSession(session, task = task, didCompleteWithError = didCompleteWithError)
    }

    override fun URLSession(session: NSURLSession, webSocketTask: NSURLSessionWebSocketTask, didOpenWithProtocol: String?): Unit = ktor.URLSession(session, webSocketTask = webSocketTask, didOpenWithProtocol = didOpenWithProtocol)

    override fun URLSession(session: NSURLSession, webSocketTask: NSURLSessionWebSocketTask, didCloseWithCode: NSURLSessionWebSocketCloseCode, reason: NSData?): Unit = ktor.URLSession(session, webSocketTask = webSocketTask, didCloseWithCode = didCloseWithCode, reason = reason)

    override fun URLSession(session: NSURLSession, task: NSURLSessionTask, willPerformHTTPRedirection: NSHTTPURLResponse, newRequest: NSURLRequest, completionHandler: (NSURLRequest?) -> Unit): Unit = ktor.URLSession(session, task = task, willPerformHTTPRedirection = willPerformHTTPRedirection, newRequest = newRequest, completionHandler = completionHandler)

    override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didReceiveChallenge: NSURLAuthenticationChallenge, completionHandler: (NSURLSessionAuthChallengeDisposition, NSURLCredential?) -> Unit): Unit = ktor.URLSession(session, task = task, didReceiveChallenge = didReceiveChallenge, completionHandler = completionHandler)
}
