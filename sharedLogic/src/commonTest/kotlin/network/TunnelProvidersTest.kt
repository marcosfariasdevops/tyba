package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.backupSectionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TunnelProvidersTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
    private fun b64(b: Int) = Base64.encode(ByteArray(32) { b.toByte() })
    private val now = 5_000_000L

    private val mullvadList =
        """
        {"locations":{"se-got":{"country":"Sweden","city":"Gothenburg"},"de-fra":{"country":"Germany","city":"Frankfurt"}},
        "wireguard":{"relays":[
        {"hostname":"se-got-wg-001","location":"se-got","active":true,"ipv4_addr_in":"192.0.2.1","public_key":"$key"},
        {"hostname":"de-fra-wg-001","location":"de-fra","active":true,"ipv4_addr_in":"192.0.2.3","public_key":"$key"}]}}
        """.trimIndent()

    private val windscribeList =
        """
        {"data":[{"id":1,"name":"Canada East","country_code":"CA","premium_only":0,"groups":[
          {"id":1,"city":"Toronto","wg_pubkey":"$key","nodes":[{"hostname":"ca-001.example","ip3":"192.0.2.12"}]}]}]}
        """.trimIndent()

    private fun windscribeConfig(preshared: Boolean = true) = buildString {
        appendLine("[Interface]")
        appendLine("PrivateKey = ${b64(1)}")
        appendLine("Address = 100.64.1.2/32")
        appendLine("DNS = 10.255.255.1")
        appendLine("[Peer]")
        appendLine("PublicKey = ${b64(2)}")
        if (preshared) appendLine("PresharedKey = ${b64(3)}")
        appendLine("Endpoint = yyz-10-wg.example:443")
        appendLine("AllowedIPs = 0.0.0.0/0")
    }

    private val device =
        """{"id":"d1","name":"happy otter","pubkey":"x","ipv4_address":"10.66.0.2/32","ipv6_address":"fc00:bbbb:bbbb:bb01::2/128","hijack_dns":false,"created":"x"}"""

    private class Seen(val log: MutableList<String> = mutableListOf())

    private fun client(seen: Seen, relays: HttpStatusCode = HttpStatusCode.OK, remove: HttpStatusCode = HttpStatusCode.NoContent, onRelays: () -> Unit = {}): HttpClient {
        val handler: MockRequestHandler = { req ->
            val path = req.url.encodedPath
            seen.log += "${req.method.value} $path"
            if (path.startsWith("/serverlist/") || path.startsWith("/public/relays/")) onRelays()
            when {
                path == "/auth/v1/token" -> respond("""{"access_token":"tok","expiry":"x"}""", HttpStatusCode.OK, json)
                path == "/accounts/v1/devices" -> respond(device, HttpStatusCode.Created, json)
                path.startsWith("/accounts/v1/devices/") -> respond("", remove, json)
                path.startsWith("/serverlist/") -> respond(windscribeList, relays, json)
                else -> respond(if (relays == HttpStatusCode.OK) mullvadList else "", relays, json)
            }
        }
        return HttpClient(MockEngine(handler)) { expectSuccess = true }
    }

    private fun graph(): TestGraph = testGraph(now = now)

    @Test fun addMullvad() = runBlocking {
        val lib = graph()
        val r = TunnelProviders(lib).addMullvad("1234 5678 9012 3456", client(Seen()))
        assertEquals(ProviderAdd.Added(ProviderKind.MULLVAD, 2), r)
        val account = assertIs<MullvadAccount>(lib.prefs.prefValue(TunnelProviderPref))
        assertEquals("d1", account.deviceId)
        assertEquals(ProviderRelays(now, lib.prefs.prefValue(TunnelRelaysPref).servers), lib.prefs.prefValue(TunnelRelaysPref))
        assertEquals(2, lib.prefs.prefValue(TunnelRelaysPref).servers.size)
        assertEquals(TunnelSource.PROVIDER, lib.prefs.prefValue(TunnelSourcePref))
        assertEquals(ServerFilter(), lib.prefs.prefValue(TunnelFilterPref))
    }

    @Test fun tooManyDevicesStoresNothing() = runBlocking {
        val lib = graph()
        val http = HttpClient(
            MockEngine {
                if (it.url.encodedPath == "/auth/v1/token") {
                    respond("""{"access_token":"tok","expiry":"x"}""", HttpStatusCode.OK, json)
                } else {
                    respond("""{"code":"MAX_DEVICES_REACHED","detail":"x"}""", HttpStatusCode.BadRequest, json)
                }
            },
        ) { expectSuccess = true }
        assertEquals(ProviderFailure.TOO_MANY_DEVICES, assertIs<ProviderAdd.Failed>(TunnelProviders(lib).addMullvad("1234567890123456", http)).reason)
        assertNull(lib.prefs.prefValue(TunnelProviderPref))
        assertEquals(TunnelSource.FILES, lib.prefs.prefValue(TunnelSourcePref))
    }

    @Test fun relayFailureDeletesDevice() = runBlocking {
        val lib = graph()
        val seen = Seen()
        val r = TunnelProviders(lib).addMullvad("1234567890123456", client(seen, relays = HttpStatusCode.InternalServerError))
        assertEquals(ProviderFailure.NETWORK, assertIs<ProviderAdd.Failed>(r).reason)
        assertTrue("DELETE /accounts/v1/devices/d1" in seen.log)
        assertNull(lib.prefs.prefValue(TunnelProviderPref))
    }

    private val notStored = ProviderAdd.Failed(ProviderFailure.SECRET_NOT_STORED, secret = SecretFailure.LOCKED)

    private fun FakeSecretVault.lock() {
        available = false
        failure = SecretFailure.LOCKED
    }

    @Test fun aFailingSecretStoreRegistersNoDeviceAndKeepsTheOldAccount() = runBlocking {
        val vault = FakeSecretVault()
        val lib = testGraph(now = now, secretVault = vault)
        TunnelProviders(lib).addMullvad("1234567890123456", client(Seen()))
        lib.prefs.set(TunnelFreeOnlyPref, true)
        val before = lib.db.settings().list()
        vault.lock()
        val seen = Seen()
        assertEquals(notStored, TunnelProviders(lib).addMullvad("6543210987654321", client(seen)))
        assertEquals(notStored, TunnelProviders(lib).addWindscribe(windscribeConfig(), client(seen)))
        assertEquals(emptyList(), seen.log)
        assertEquals(before, lib.db.settings().list())
    }

    @Test fun aSecretStoreThatFailsAfterTheDeviceWasRegisteredDeletesItAndStoresNothing() = runBlocking {
        val vault = FakeSecretVault()
        val lib = testGraph(now = now, secretVault = vault)
        val seen = Seen()
        assertEquals(notStored, TunnelProviders(lib).addMullvad("1234567890123456", client(seen) { vault.lock() }))
        assertTrue("DELETE /accounts/v1/devices/d1" in seen.log)
        assertEquals(emptyList(), lib.db.settings().list())
    }

    @Test fun aSecretStoreThatFailsWhileTheWindscribeServersAreFetchedStoresNothing() = runBlocking {
        val vault = FakeSecretVault()
        val lib = testGraph(now = now, secretVault = vault)
        assertEquals(notStored, TunnelProviders(lib).addWindscribe(windscribeConfig(), client(Seen()) { vault.lock() }))
        assertEquals(emptyList(), lib.db.settings().list())
    }

    @Test fun aCancelDuringTheDeviceRollbackStopsTheAdd() = runBlocking<Unit> {
        val lib = graph()
        lateinit var add: Job
        var returned = false
        val http = HttpClient(
            MockEngine { req ->
                val path = req.url.encodedPath
                when {
                    path == "/auth/v1/token" -> respond("""{"access_token":"tok","expiry":"x"}""", HttpStatusCode.OK, json)

                    path == "/accounts/v1/devices" -> respond(device, HttpStatusCode.Created, json)

                    // why: the relay list fails, so the add rolls the device back; the caller is cancelled while that request is out
                    path.startsWith("/accounts/v1/devices/") -> {
                        add.cancel()
                        awaitCancellation()
                    }

                    else -> respond("", HttpStatusCode.InternalServerError, json)
                }
            },
        ) { expectSuccess = true }
        add = launch {
            TunnelProviders(lib).addMullvad("1234567890123456", http)
            returned = true
        }
        add.join()
        assertTrue(add.isCancelled)
        assertFalse(returned)
        assertNull(lib.prefs.prefValue(TunnelProviderPref))
    }

    @Test fun badAccountNumberSendsNothing() = runBlocking {
        val seen = Seen()
        val r = TunnelProviders(graph()).addMullvad("12", client(seen))
        assertEquals(ProviderFailure.BAD_ACCOUNT_NUMBER, assertIs<ProviderAdd.Failed>(r).reason)
        assertTrue(seen.log.isEmpty())
    }

    @Test fun addWindscribe() = runBlocking {
        val lib = graph()
        val seen = Seen()
        assertEquals(ProviderAdd.Added(ProviderKind.WINDSCRIBE, 1), TunnelProviders(lib).addWindscribe(windscribeConfig(), client(seen)))
        assertTrue(seen.log.single().startsWith("GET /serverlist/mob-v2/1/"))
        assertIs<WindscribeAccount>(lib.prefs.prefValue(TunnelProviderPref))
        val no = TunnelProviders(lib).addWindscribe(windscribeConfig(preshared = false), client(Seen()))
        assertEquals(ProviderFailure.NO_PRESHARED_KEY, assertIs<ProviderAdd.Failed>(no).reason)
    }

    @Test fun aNewWindscribeAccountForgetsThePortThatAnsweredTheOldOne() = runBlocking {
        val lib = graph()
        TunnelProviders(lib).addWindscribe(windscribeConfig(), client(Seen()))
        lib.prefs.set(TunnelWindscribePortPref, 53)
        TunnelProviders(lib).addWindscribe(windscribeConfig(), client(Seen()))
        assertEquals(0, lib.prefs.prefValue(TunnelWindscribePortPref))
    }

    @Test fun removingTheAccountForgetsThePortThatAnswered() = runBlocking {
        val lib = graph()
        TunnelProviders(lib).addWindscribe(windscribeConfig(), client(Seen()))
        lib.prefs.set(TunnelWindscribePortPref, 53)
        TunnelProviders(lib).remove(client(Seen()))
        assertEquals(0, lib.prefs.prefValue(TunnelWindscribePortPref))
    }

    @Test fun removeWithoutFilesTurnsTunnelOff() = runBlocking {
        val lib = graph()
        val seen = Seen()
        TunnelProviders(lib).addMullvad("1234567890123456", client(seen))
        lib.prefs.set(TunnelOnPref, true)
        lib.prefs.set(TunnelFreeOnlyPref, true)
        assertTrue(TunnelProviders(lib).remove(client(seen)))
        assertTrue("DELETE /accounts/v1/devices/d1" in seen.log)
        assertNull(lib.prefs.prefValue(TunnelProviderPref))
        assertEquals(ProviderRelays(), lib.prefs.prefValue(TunnelRelaysPref))
        assertFalse(lib.prefs.prefValue(TunnelFreeOnlyPref))
        assertFalse(lib.prefs.prefValue(TunnelOnPref))
        assertEquals(TunnelSource.FILES, lib.prefs.prefValue(TunnelSourcePref))
    }

    @Test fun removeWithFilesKeepsTunnelOn() = runBlocking {
        val lib = graph()
        TunnelProviders(lib).addMullvad("1234567890123456", client(Seen()))
        lib.prefs.set(TunnelServersPref, listOf(TunnelServer("a", "[Interface]")))
        lib.prefs.set(TunnelOnPref, true)
        TunnelProviders(lib).remove(client(Seen()))
        assertTrue(lib.prefs.prefValue(TunnelOnPref))
        assertEquals(TunnelSource.FILES, lib.prefs.prefValue(TunnelSourcePref))
    }

    @Test fun removeFailureStillClears() = runBlocking {
        val lib = graph()
        TunnelProviders(lib).addMullvad("1234567890123456", client(Seen()))
        assertFalse(TunnelProviders(lib).remove(client(Seen(), remove = HttpStatusCode.InternalServerError)))
        assertNull(lib.prefs.prefValue(TunnelProviderPref))
    }

    @Test fun refreshWaitsADayThenFetchesAndKeepsOnFailure() = runBlocking {
        var time = now
        val seen = Seen()
        val http = client(seen)
        val lib = testGraph(http = http, clock = { time })
        lib.prefs.set(TunnelProviderPref, MullvadAccount("1", "d", "n", "k", "10.0.0.2/32"))
        lib.prefs.set(TunnelRelaysPref, ProviderRelays(now, listOf(ProviderServer("old", "se", "Sweden", "G", key, "192.0.2.9"))))
        assertFalse(TunnelProviders(lib).refreshRelays())
        assertTrue(seen.log.isEmpty())
        time += RELAY_REFRESH_MILLIS
        assertTrue(TunnelProviders(lib).refreshRelays())
        assertEquals(time, lib.prefs.prefValue(TunnelRelaysPref).fetchedAtMillis)
        assertEquals(2, lib.prefs.prefValue(TunnelRelaysPref).servers.size)

        val failing = testGraph(http = client(Seen(), relays = HttpStatusCode.InternalServerError), clock = { time })
        failing.prefs.set(TunnelProviderPref, MullvadAccount("1", "d", "n", "k", "10.0.0.2/32"))
        failing.prefs.set(TunnelRelaysPref, ProviderRelays(0, listOf(ProviderServer("old", "se", "Sweden", "G", key, "192.0.2.9"))))
        assertFalse(TunnelProviders(failing).refreshRelays())
        assertEquals("old", failing.prefs.prefValue(TunnelRelaysPref).servers.single().hostname)
    }

    @Test fun configs() {
        val server = ProviderServer("se-got-wg-001", "se", "Sweden", "G", key, "192.0.2.1")
        val m = MullvadAccount("1", "d", "n", "pk", "10.0.0.2/32", "fc00::2/128").config(server)
        assertEquals("192.0.2.1", m.peer.endpointHost)
        assertEquals(51820, m.peer.endpointPort)
        assertEquals(listOf("10.64.0.1"), m.dns)
        assertEquals(listOf("10.0.0.2/32", "fc00::2/128"), m.addresses)
        assertNull(m.peer.presharedKey)
        val w = WindscribeAccount("pk", listOf("100.64.1.2/32"), "psk", 443, listOf("10.255.255.1")).config(server)
        assertEquals("psk", w.peer.presharedKey)
        assertEquals(443, w.peer.endpointPort)
        assertEquals(listOf("10.255.255.1"), w.dns)
    }

    @Test fun candidatesFreeOnlyForWindscribeOnly() {
        val relays = ProviderRelays(1, listOf(ProviderServer("a", "se", "S", "G", key, "1.1.1.1", premium = true), ProviderServer("b", "se", "S", "G", key, "1.1.1.2")))
        val w = WindscribeAccount("pk", listOf("1/32"), "p", 443, emptyList())
        val m = MullvadAccount("1", "d", "n", "k", "10.0.0.2/32")
        assertEquals(listOf("b"), relays.candidates(w, ServerFilter(), true).map { it.hostname })
        assertEquals(2, relays.candidates(m, ServerFilter(), true).size)
        assertTrue(relays.candidates(null, ServerFilter(), false).isEmpty())
    }

    @Test fun gate() {
        val account = MullvadAccount("1", "d", "n", "k", "10.0.0.2/32")
        val files = listOf(TunnelServer("a", "x"))
        assertTrue(tunnelWanted(true, TunnelSource.PROVIDER, emptyList(), account))
        assertFalse(tunnelWanted(true, TunnelSource.PROVIDER, files, null))
        assertTrue(tunnelWanted(true, TunnelSource.FILES, files, null))
        assertFalse(tunnelWanted(false, TunnelSource.FILES, files, null))
    }

    @Test fun deviceOnly() {
        listOf(
            TunnelSourcePref, TunnelProviderPref, TunnelRelaysPref, TunnelFilterPref, TunnelFreeOnlyPref,
            TunnelProviderCurrentPref, TunnelRotateVideoPref, TunnelRotateMinutesPref, TunnelRotateStartPref, TunnelWindscribePortPref,
        ).forEach { assertNull(backupSectionOf(it.key), it.key) }
    }
}
