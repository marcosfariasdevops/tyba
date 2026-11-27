package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MullvadApiTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val number = "1234567890123456"

    private fun client(handler: MockRequestHandler) = HttpClient(MockEngine(handler)) { expectSuccess = true }

    @Test fun loginRegistersDevice() = runBlocking {
        val seen = mutableListOf<String>()
        var pubkey: String? = null
        val api = MullvadApi(
            client { req ->
                seen += "${req.method.value} ${req.url.encodedPath}"
                val body = Json.parseToJsonElement(req.body.toByteArray().decodeToString()).jsonObject
                if (req.url.encodedPath == "/auth/v1/token") {
                    assertEquals(number, body.getValue("account_number").jsonPrimitive.content)
                    respond("""{"access_token":"tok","expiry":"x"}""", HttpStatusCode.OK, json)
                } else {
                    assertEquals("Bearer tok", req.headers[HttpHeaders.Authorization])
                    assertFalse(body.getValue("hijack_dns").jsonPrimitive.boolean)
                    pubkey = body.getValue("pubkey").jsonPrimitive.content
                    respond(
                        """{"id":"d1","name":"calm fox","pubkey":"$pubkey","ipv4_address":"10.1.2.3","ipv6_address":"fc00::1/128","hijack_dns":false,"created":"x"}""",
                        HttpStatusCode.Created,
                        json,
                    )
                }
            },
        )
        val account = api.login("1234 5678-9012 3456")
        assertEquals(listOf("POST /auth/v1/token", "POST /accounts/v1/devices"), seen)
        assertEquals(wireGuardPublicKey(account.privateKey), pubkey)
        assertEquals(number, account.accountNumber)
        assertEquals("d1", account.deviceId)
        assertEquals("10.1.2.3/32", account.ipv4Address)
        assertEquals("fc00::1/128", account.ipv6Address)
    }

    @Test fun errorCodes() = runBlocking {
        val full = MullvadApi(client { respond("""{"code":"MAX_DEVICES_REACHED","detail":"too many"}""", HttpStatusCode.BadRequest, json) })
        val e = assertFailsWith<MullvadException> { full.addDevice("t", "k") }
        assertEquals(MullvadError.MAX_DEVICES_REACHED, e.error)
        val odd = MullvadApi(client { respond("""{"code":"WEIRD","detail":"x"}""", HttpStatusCode.BadRequest, json) })
        assertEquals(MullvadError.OTHER, assertFailsWith<MullvadException> { odd.token(number) }.error)
    }

    @Test fun removeDevice() = runBlocking {
        MullvadApi(client { respond("", HttpStatusCode.NoContent) }).removeDevice("t", "d1")
        val gone = MullvadApi(
            client { req ->
                assertEquals(HttpMethod.Delete, req.method)
                respond("""{"code":"DEVICE_NOT_FOUND"}""", HttpStatusCode.NotFound, json)
            },
        )
        gone.removeDevice("t", "d1")
        val bad = MullvadApi(client { respond("""{"code":"INVALID_ACCESS_TOKEN"}""", HttpStatusCode.Unauthorized, json) })
        assertEquals(MullvadError.INVALID_ACCESS_TOKEN, assertFailsWith<MullvadException> { bad.removeDevice("t", "d1") }.error)
    }

    @Test fun normalize() {
        assertEquals(number, normalizeMullvadAccount("1234 5678-9012 3456"))
        assertNull(normalizeMullvadAccount("123456789012345"))
        assertNull(normalizeMullvadAccount("123456789012345a"))
    }

    @Test fun toStringHidesSecrets() {
        val s = MullvadAccount(number, "d1", "calm fox", "SECRETKEY", "10.1.2.3/32").toString()
        assertTrue(number !in s && "SECRETKEY" !in s)
    }
}
