package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okio.IOException
import kotlin.random.Random

/** The Mullvad API origin. */
public const val MULLVAD_API: String = "https://api.mullvad.net"

private const val ACCOUNT_DIGITS = 16

/** The 16 digits of an account number typed with spaces or dashes, or null when it is not one. */
public fun normalizeMullvadAccount(text: String): String? = text.filterNot { it == ' ' || it == '-' }.takeIf { it.length == ACCOUNT_DIGITS && it.all { c -> c in '0'..'9' } }

/** The `code` values the Mullvad API answers with; anything else is [OTHER]. */
public enum class MullvadError { MAX_DEVICES_REACHED, PUBKEY_IN_USE, INVALID_ACCOUNT, INVALID_ACCESS_TOKEN, DEVICE_NOT_FOUND, OTHER }

/** A non-success answer of the Mullvad API. */
public class MullvadException(public val error: MullvadError, message: String) : IOException(message)

/** A device registered on a Mullvad account. */
public data class MullvadDevice(val id: String, val name: String, val pubkey: String, val ipv4Address: String, val ipv6Address: String?)

/** The part of the Mullvad account API Tyba uses. An account allows 5 devices. */
public class MullvadApi(private val http: HttpClient, private val base: String = MULLVAD_API) {
    private suspend fun call(method: HttpMethod, path: String, token: String? = null, body: JsonObject? = null): String {
        val response: HttpResponse = http.request("$base$path") {
            this.method = method
            // why: the caller's client may throw on non-2xx, and this class maps the error itself
            expectSuccess = false
            token?.let { header(HttpHeaders.Authorization, "Bearer $it") }
            if (body != null) {
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        }
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) throw error(response.status.value, text)
        return text
    }

    private fun error(status: Int, text: String): MullvadException {
        val obj = runCatching { lenientJson.parseToJsonElement(text).jsonObject }.getOrNull()
        val code = obj?.get("code")?.jsonPrimitive?.contentOrNull
        val detail = obj?.get("detail")?.jsonPrimitive?.contentOrNull
        return MullvadException(MullvadError.entries.firstOrNull { it.name == code } ?: MullvadError.OTHER, detail ?: "HTTP $status")
    }

    /** Trades the account number for an access token. */
    public suspend fun token(accountNumber: String): String {
        val text = call(HttpMethod.Post, "/auth/v1/token", body = buildJsonObject { put("account_number", accountNumber) })
        return lenientJson.parseToJsonElement(text).jsonObject.getValue("access_token").jsonPrimitive.content
    }

    /** Registers [publicKey] as a device. */
    public suspend fun addDevice(token: String, publicKey: String): MullvadDevice {
        val text = call(
            HttpMethod.Post,
            "/accounts/v1/devices",
            token,
            buildJsonObject {
                put("pubkey", publicKey)
                put("hijack_dns", false)
            },
        )
        val o = lenientJson.parseToJsonElement(text).jsonObject
        fun str(key: String) = o.getValue(key).jsonPrimitive.content
        return MullvadDevice(str("id"), str("name"), str("pubkey"), str("ipv4_address"), (o["ipv6_address"] as? JsonPrimitive)?.contentOrNull)
    }

    /** Removes a device; one that is already gone counts as removed. */
    public suspend fun removeDevice(token: String, id: String) {
        try {
            call(HttpMethod.Delete, "/accounts/v1/devices/$id", token)
        } catch (e: MullvadException) {
            if (e.error != MullvadError.DEVICE_NOT_FOUND) throw e
        }
    }

    /**
     * Registers a fresh key pair as a device of [accountNumber] and returns the account to store. [random] makes the key pair: it must be a
     * CSPRNG such as `secureRandom()`, never a seeded or default `Random`.
     */
    public suspend fun login(accountNumber: String, random: Random = secureRandom()): MullvadAccount {
        val number = normalizeMullvadAccount(accountNumber) ?: throw MullvadException(MullvadError.INVALID_ACCOUNT, "Not a 16-digit account number")
        val keys = generateWireGuardKeyPair(random)
        val device = addDevice(token(number), keys.publicKey)
        return MullvadAccount(
            accountNumber = number,
            deviceId = device.id,
            deviceName = device.name,
            privateKey = keys.privateKey,
            ipv4Address = device.ipv4Address.withPrefix("/32"),
            ipv6Address = device.ipv6Address?.withPrefix("/128"),
        )
    }
}

private fun String.withPrefix(suffix: String): String = if ('/' in this) this else this + suffix
