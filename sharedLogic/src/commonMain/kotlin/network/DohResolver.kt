package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.content.ByteArrayContent
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import okio.IOException
import kotlin.time.Duration.Companion.seconds

private val DNS_MESSAGE = ContentType("application", "dns-message")
private val DOH_TIMEOUT = 10.seconds
private const val MAX_ANSWER = 64 * 1024

/** The URL of the DNS-over-HTTPS resolver these settings choose; null without one. Throws [IOException] for one that cannot be used, so no lookup falls back to the system. */
internal fun NetworkSettings.dohUrlOrThrow(): String? = when (doh) {
    DohProvider.OFF -> null
    DohProvider.CUSTOM -> parseDohUrl(dohUrl) ?: throw IOException("no DNS-over-HTTPS URL")
    else -> doh.url
}

/** The addresses that reach the resolver of these settings: its own, so the system's resolver is not asked, or none for a custom one. */
internal fun NetworkSettings.dohBootstrap(host: String): List<IpAddress> = if (dohUrlOrThrow()?.let { Url(it).host }.equals(host, ignoreCase = true)) {
    doh.bootstrap.map(::resolveLiteral)
} else {
    throw IOException("$host is not the DNS-over-HTTPS resolver")
}

/** [host]'s addresses from the DNS-over-HTTPS resolver at [url] (RFC 8484), IPv6 and IPv4 in turn, asked through [client]. */
internal suspend fun dohLookup(client: HttpClient, url: String, host: String): List<IpAddress> {
    val answers = supervisorScope { listOf(DnsType.AAAA, DnsType.A).map { type -> async { runCatching { ask(client, url, host, type) } } }.awaitAll() }
    val found = answers.map { it.getOrDefault(emptyList()) }
    // why: one family may fail alone, as the other platforms' resolver allows
    if (found.all { it.isEmpty() }) throw IOException("cannot resolve $host", answers.firstNotNullOfOrNull { it.exceptionOrNull() })
    return (0 until found.maxOf { it.size }).flatMap { i -> found.mapNotNull { it.getOrNull(i) } }
}

private suspend fun ask(client: HttpClient, url: String, host: String, type: DnsType): List<IpAddress> {
    val query = dnsQuery(host, type)
    val answer = withTimeoutOrNull(DOH_TIMEOUT) {
        client.preparePost(url) {
            header(HttpHeaders.Accept, DNS_MESSAGE)
            setBody(ByteArrayContent(query, DNS_MESSAGE))
        }.execute { response ->
            if (response.status != HttpStatusCode.OK) throw IOException("the resolver answered HTTP ${response.status.value}")
            response.bodyAsChannel().readBuffer(MAX_ANSWER + 1L).readByteArray()
        }
    } ?: throw IOException("the resolver did not answer in time")
    if (answer.size > MAX_ANSWER) throw IOException("the resolver's answer is too large")
    return dnsAddresses(answer, type)
}
