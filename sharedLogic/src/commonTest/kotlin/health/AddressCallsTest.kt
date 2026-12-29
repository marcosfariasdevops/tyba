package io.gitlab.marcosfariasdev.tyba.sharedlogic.health

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressHour
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.last24h
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.withAddresses
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Address
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_ADDRESSES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimitedHttp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.addressOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private const val HOUR = 3_600_000L

class AddressCallsTest {
    @Test fun anAddressKeepsTheServerAndThePlainWordsOfThePath() {
        assertEquals(Address("api.a.example", "/youtubei/v1/browse"), addressOf("https://API.a.example/youtubei/v1/browse?key=secret#x"))
        assertEquals(Address("a.example", "/"), addressOf("https://a.example"))
        assertEquals(Address("a.example", "/feed/videos.xml"), addressOf("https://a.example/feed/videos.xml"))
    }

    @Test fun whatChangesFromOneRequestToTheNextIsHidden() {
        assertEquals(Address("a.example", "/v1/channel/…"), addressOf("https://a.example/v1/channel/somebody"))
        assertEquals(Address("a.example", "/items/…"), addressOf("https://a.example/items/UCx7aQ91"))
        assertEquals(Address("a.example", "/…/about"), addressOf("https://a.example/@somebody/about"))
        assertEquals(Address("a.example", "/key/…"), addressOf("https://a.example/key/9f2c/8d1e%3D"))
        assertEquals(Address("a.example", "/search/…"), addressOf("https://a.example/search/cats"))
        assertEquals(Address("a.example", "/tags/…"), addressOf("https://a.example/tags/a/b"))
    }

    @Test fun eachCallIsCountedUnderItsAddress() = runTest {
        val pacers = Pacers { 0 }
        val http = RateLimitedHttp({ HttpResponse(it.url, if ("player" in it.url) 429 else 200, emptyMap(), "") }, "ext", RateLimit.Off, pacers)
        listOf("https://a.example/browse", "https://a.example/browse", "https://a.example/player", "https://b.example/browse").forEach { http.fetchWithoutRedirects(HttpRequest(it)) }
        val calls = pacers.pending("ext")
        assertEquals(CallCount(2), calls.addresses.getValue(Address("a.example", "/browse")))
        assertEquals(CallCount(1, 1), calls.addresses.getValue(Address("a.example", "/player")))
        assertEquals(listOf("a.example" to 3, "b.example" to 1), calls.hosts().map { it.name to it.calls.calls })
        assertEquals(listOf("/browse" to 2, "/player" to 1), calls.paths("a.example").map { it.name to it.calls.calls })
        assertEquals(1, calls.hosts().first().calls.refusals)
    }

    @Test fun addressesAreStoredByTheHourAndForgottenAfterADay() {
        val address = Address("a.example", "/browse")
        val one = mapOf("ext" to CallCount(1, addresses = mapOf(address to CallCount(1))))
        val log = emptyMap<String, List<AddressHour>>().withAddresses(one, 10 * HOUR).withAddresses(one, 10 * HOUR + 1).withAddresses(one, 11 * HOUR)
        assertEquals(CallCount(3), log.last24h("ext", 11 * HOUR).addresses.getValue(address))
        assertEquals(CallCount(1), log.last24h("ext", 34 * HOUR + 1).addresses.getValue(address))
    }

    @Test fun anyWriteForgetsTheOldAddressesOfEverySource() {
        val one = mapOf("gone" to CallCount(1, addresses = mapOf(Address("a.example", "/") to CallCount(1))))
        val log = emptyMap<String, List<AddressHour>>().withAddresses(one, 10 * HOUR)
        assertEquals(emptyMap(), log.withAddresses(emptyMap(), 35 * HOUR))
    }

    @Test fun pastTheMostAddressesKeptTheRestShareOne() {
        val sum = (0..MAX_ADDRESSES + 2).fold(CallCount()) { acc, i -> acc + CallCount(1, addresses = mapOf(Address("h$i.example", "/") to CallCount(1))) }
        assertEquals(MAX_ADDRESSES + 1, sum.addresses.size)
        assertEquals(CallCount(3), sum.addresses.getValue(Address("…", "/…")))
    }
}
