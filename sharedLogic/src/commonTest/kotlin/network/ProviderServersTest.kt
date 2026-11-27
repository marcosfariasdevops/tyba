package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProviderServersTest {
    private val key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="

    private val mullvad =
        """
        {"locations":{"se-got":{"country":"Sweden","city":"Gothenburg","latitude":1,"longitude":2},
        "se-sto":{"country":"Sweden","city":"Stockholm","latitude":1,"longitude":2},
        "de-fra":{"country":"Germany","city":"Frankfurt","latitude":1,"longitude":2}},
        "wireguard":{"relays":[
        {"hostname":"se-got-wg-001","location":"se-got","active":true,"ipv4_addr_in":"192.0.2.1","ipv6_addr_in":"2001:db8::1","public_key":"$key","include_in_country":true},
        {"hostname":"se-sto-wg-002","location":"se-sto","active":true,"ipv4_addr_in":"192.0.2.2","public_key":"$key","include_in_country":false},
        {"hostname":"de-fra-wg-001","location":"de-fra","active":true,"ipv4_addr_in":"192.0.2.3","public_key":"$key"},
        {"hostname":"se-got-wg-009","location":"se-got","active":false,"ipv4_addr_in":"192.0.2.9","public_key":"$key"}]}}
        """.trimIndent()

    private val windscribe =
        """
        {"data":[
        {"id":1,"name":"Canada East","country_code":"CA","premium_only":0,"groups":[
          {"id":1,"city":"Toronto","wg_pubkey":"$key","nodes":[
            {"hostname":"ca-001.example","ip":"192.0.2.10","ip2":"192.0.2.11","ip3":"192.0.2.12"},
            {"hostname":"ca-002.example","ip":"192.0.2.13"}]}]},
        {"id":2,"name":"Germany","country_code":"DE","premium_only":1,"groups":[
          {"id":2,"city":"Frankfurt","wg_pubkey":"$key","nodes":[{"hostname":"de-001.example","ip3":"192.0.2.20"}]}]}
        ]}
        """.trimIndent()

    @Test
    fun parsesMullvad() {
        val servers = parseMullvadRelays(mullvad)
        assertEquals(3, servers.size)
        assertEquals("se", servers[0].countryCode)
        assertEquals("Sweden", servers[0].country)
        assertEquals("Gothenburg", servers[0].city)
        assertEquals("2001:db8::1", servers[0].ipv6)
        assertFalse(servers[1].inCountry)
    }

    @Test
    fun mullvadFilters() {
        val servers = parseMullvadRelays(mullvad)
        assertEquals(listOf("se-got-wg-001"), servers.matching(ServerFilter("se")).map { it.hostname })
        assertEquals(listOf("se-sto-wg-002"), servers.matching(ServerFilter("se", "Stockholm")).map { it.hostname })
        assertEquals(3, servers.matching(ServerFilter()).size)
    }

    @Test
    fun parsesWindscribe() {
        val servers = parseWindscribeServers(windscribe)
        assertEquals(2, servers.size)
        assertEquals("192.0.2.12", servers[0].ipv4)
        assertEquals(key, servers[0].publicKey)
        assertEquals("Toronto", servers[0].city)
        assertFalse(servers[0].premium)
        assertTrue(servers[1].premium)
        assertEquals(listOf("ca-001.example"), servers.matching(ServerFilter(), freeOnly = true).map { it.hostname })
    }

    @Test
    fun garbageThrows() {
        assertFailsWith<ServerListException> { parseMullvadRelays("\"hello\"") }
        assertFailsWith<ServerListException> { parseMullvadRelays("{}") }
        assertFailsWith<ServerListException> { parseWindscribeServers("\"hello\"") }
        assertFailsWith<ServerListException> { parseWindscribeServers("{}") }
        assertFailsWith<ServerListException> { parseWindscribeServers("not json") }
    }

    @Test
    fun picks() {
        val servers = parseMullvadRelays(mullvad)
        assertEquals("se-sto-wg-002", servers.next("se-got-wg-001")?.hostname)
        assertEquals("se-got-wg-001", servers.next("de-fra-wg-001")?.hostname)
        assertEquals("se-got-wg-001", servers.next("unknown")?.hostname)
        assertNull(emptyList<ProviderServer>().next("x"))
        assertEquals("se-got-wg-001", servers.current("unknown")?.hostname)
        assertEquals("de-fra-wg-001", servers.current("de-fra-wg-001")?.hostname)
        val random = Random(1)
        repeat(20) { assertNotEquals("se-got-wg-001", servers.randomOther("se-got-wg-001", random)?.hostname) }
        assertEquals("se-got-wg-001", servers.take(1).randomOther("se-got-wg-001")?.hostname)
        assertNull(emptyList<ProviderServer>().randomOther("x"))
    }

    @Test
    fun countriesSorted() {
        val list = parseMullvadRelays(mullvad) + parseWindscribeServers(windscribe)
        val countries = list.countries()
        assertEquals(listOf("Canada East", "Germany", "Sweden"), countries.map { it.name })
        assertEquals(listOf("Frankfurt"), countries[1].cities)
        assertEquals(listOf("Gothenburg", "Stockholm"), countries[2].cities)
    }

    @Test
    fun windscribeUrl() {
        assertTrue(windscribeServersUrl(1_700_000_000_123).endsWith("/1700000000"))
    }
}
