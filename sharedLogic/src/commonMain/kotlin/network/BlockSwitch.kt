package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import okhttp3.Interceptor
import okhttp3.Response
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.incrementAndFetch

/**
 * Counts consecutive refusals ([codes]) per request host. At [threshold] it calls [switch] (blocking) when [canSwitch] allows, then
 * retries the request once and returns that response (ADR 0009). Any other response resets its host.
 */
internal class BlockSwitch(
    private val canSwitch: () -> Boolean,
    private val switch: () -> Unit,
    private val threshold: Int = 3,
    private val codes: Set<Int> = setOf(429, 403),
) : Interceptor {
    private val refusals = concurrentMap<String, AtomicInt>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        val count = refusals.getOrCreate(request.url.host) { AtomicInt(0) }
        if (response.code !in codes) {
            count.store(0)
            return response
        }
        if (count.incrementAndFetch() < threshold || !canSwitch()) return response
        refusals.clear()
        val body = request.body
        // why: a one-shot body is gone after the first try, so that call keeps its refusal and only later calls use the new server
        if (body != null && body.isOneShot()) {
            switch()
            return response
        }
        response.close()
        switch()
        return chain.proceed(request)
    }
}
