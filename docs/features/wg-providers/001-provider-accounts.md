---
id: 001.3
title: Provider accounts - X25519 keys, Mullvad API client, Windscribe config import
wave: 001
depends_on: []
---

## Goal
Issue #255 (ADR 0094). The account side of the providers: a WireGuard key pair, a Mullvad API client (token, register device, delete device), the Windscribe generator-config import, and the stored `ProviderAccount` type.

## Scope
In: new files in `:sharedLogic`, package `io.gitlab.marcosfariasdev.tyba.sharedlogic.network`, and their tests.
Not in: prefs, the relay list (001.2), `TunnelControl`, UI.

## Files
- `sharedLogic/src/commonMain/kotlin/network/WireGuardKeys.kt` (new)
- `sharedLogic/src/commonMain/kotlin/network/ProviderAccount.kt` (new)
- `sharedLogic/src/commonMain/kotlin/network/MullvadApi.kt` (new)
- `sharedLogic/src/commonMain/kotlin/network/WindscribeImport.kt` (new)
- `sharedLogic/src/commonTest/kotlin/network/WireGuardKeysTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/network/MullvadApiTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/network/WindscribeImportTest.kt` (new)

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step and end each commit message with `Refs #255`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`); run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` before the last commit. Comments: only `// why:`. KDoc on every public and internal declaration (`explicitApi()`). BouncyCastle (`libs.bouncycastle`, bcprov 1.87) and Ktor client core are already dependencies of `sharedLogic` commonMain; `ktor-client-mock` is a commonTest dependency. Tests: no mocks except Ktor's `MockEngine` (`io.ktor.client.engine.mock.MockEngine`, `respond`), which is the repo's HTTP test pattern (see `sharedLogic/src/commonTest/kotlin/integrations/IntegrationsTest.kt`). No real network. Existing helpers to reuse: `parseWireGuardConfig(name, text)`, `WireGuardConfigException(problem)` and `ConfigProblem` in `network/WireGuardConfig.kt`; `lenientJson` in `...sharedlogic.extension` (internal, same module).

1. `WireGuardKeys.kt`:
```kotlin
public data class WireGuardKeyPair(val privateKey: String, val publicKey: String) // standard base64 of 32 bytes each
public fun generateWireGuardKeyPair(random: java.security.SecureRandom = java.security.SecureRandom()): WireGuardKeyPair
public fun wireGuardPublicKey(privateKey: String): String
```
Use `org.bouncycastle.math.ec.rfc7748.X25519`: `X25519.generatePrivateKey(random, k)` and `X25519.generatePublicKey(k, 0, pub, 0)`. Encode with `java.util.Base64.getEncoder()`. Override `toString()` of `WireGuardKeyPair` so it never prints the private key. Test (`WireGuardKeysTest`) with the RFC 7748 §6.1 vector:
- private `77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a` gives public `8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a` (hex; convert to base64 in the test).
- Two generated pairs differ, and each public key equals `wireGuardPublicKey(privateKey)`.
- Commit.

2. `ProviderAccount.kt`:
```kotlin
public enum class ProviderKind { MULLVAD, WINDSCRIBE }

@Serializable
public sealed interface ProviderAccount { public val kind: ProviderKind }

@Serializable @SerialName("mullvad")
public data class MullvadAccount(
    val accountNumber: String, val deviceId: String, val deviceName: String,
    val privateKey: String, val ipv4Address: String, val ipv6Address: String? = null,
) : ProviderAccount { override val kind: ProviderKind get() = ProviderKind.MULLVAD }

@Serializable @SerialName("windscribe")
public data class WindscribeAccount(
    val privateKey: String, val addresses: List<String>, val presharedKey: String, val port: Int, val dns: List<String>,
) : ProviderAccount { override val kind: ProviderKind get() = ProviderKind.WINDSCRIBE }
```
Override `toString()` on both so they never print the account number, private key or PresharedKey (e.g. `MullvadAccount(deviceName=...)`). Add a `// why:` line: these are secrets kept device-only (ADR 0094). Commit.

3. `MullvadApi.kt` (verified API, base `https://api.mullvad.net`):
```kotlin
public const val MULLVAD_API: String = "https://api.mullvad.net"
public fun normalizeMullvadAccount(text: String): String?  // drop spaces and dashes; exactly 16 digits, else null
public enum class MullvadError { MAX_DEVICES_REACHED, PUBKEY_IN_USE, INVALID_ACCOUNT, INVALID_ACCESS_TOKEN, DEVICE_NOT_FOUND, OTHER }
public class MullvadException(public val error: MullvadError, message: String) : java.io.IOException(message)
public data class MullvadDevice(val id: String, val name: String, val pubkey: String, val ipv4Address: String, val ipv6Address: String?)
public class MullvadApi(private val http: HttpClient, private val base: String = MULLVAD_API) {
    public suspend fun token(accountNumber: String): String
    public suspend fun addDevice(token: String, publicKey: String): MullvadDevice
    public suspend fun removeDevice(token: String, id: String)
    public suspend fun login(accountNumber: String, random: java.security.SecureRandom = java.security.SecureRandom()): MullvadAccount
}
```
- `token`: `POST $base/auth/v1/token` with JSON body `{"account_number":"<n>"}` returns `{"access_token","expiry"}`; return `access_token`.
- `addDevice`: `POST $base/accounts/v1/devices` with header `Authorization: Bearer <token>` and body `{"pubkey":"<base64>","hijack_dns":false}`. It answers 201 with `{id,name,pubkey,ipv4_address,ipv6_address,hijack_dns,created}`.
- `removeDevice`: `DELETE $base/accounts/v1/devices/{id}` answers 204. Treat a `DEVICE_NOT_FOUND` error as success.
- `login`: normalized number in, then `generateWireGuardKeyPair`, `token`, `addDevice`; returns a `MullvadAccount`.
  - Addresses: if `ipv4_address` lacks a `/`, append `/32`; if `ipv6_address` lacks one, append `/128`.
- Every request sets `expectSuccess = false` in its request builder, so a caller's client with `expectSuccess = true` does not throw. Set `contentType(ContentType.Application.Json)` and a JSON string body (build it with `buildJsonObject`; no content-negotiation plugin needed).
- A non-2xx answer: parse `{"code","detail"}` and throw `MullvadException(MullvadError.entries.firstOrNull { it.name == code } ?: OTHER, detail ?: "HTTP <status>")`. Transport `IOException`s propagate.
- Write a KDoc note that the account allows 5 devices.
- Commit.

4. `MullvadApiTest.kt` with `HttpClient(MockEngine { req -> ... }) { expectSuccess = true }`:
   - `login` sends the token request (check method, path `/auth/v1/token`, body has `account_number`), then the device request with `Authorization: Bearer tok` and a body whose `pubkey` equals `wireGuardPublicKey(account.privateKey)` and `hijack_dns` false.
   - The 201 answer maps to the account (`/32` added to a bare IPv4).
   - A 400 with `{"code":"MAX_DEVICES_REACHED","detail":"..."}` throws `MullvadException` with that error; an unknown code gives `OTHER`.
   - `removeDevice` accepts 204, and a 404 with `DEVICE_NOT_FOUND`, without throwing; a 401 `INVALID_ACCESS_TOKEN` throws.
   - `normalizeMullvadAccount("1234 5678-9012 3456") == "1234567890123456"`; 15 digits or letters give null.
   - `MullvadAccount.toString()` does not contain the account number or private key.
   - Commit.

5. `WindscribeImport.kt`:
```kotlin
public const val WINDSCRIBE_DNS: String = "10.255.255.1"
public sealed interface WindscribeImport {
    public data class Ok(val account: WindscribeAccount) : WindscribeImport
    public data class Invalid(val problem: ConfigProblem) : WindscribeImport
    public data object NoPresharedKey : WindscribeImport
}
public fun parseWindscribeConfig(text: String): WindscribeImport
```
- Parse with `parseWireGuardConfig("Windscribe", text)`; catch `WireGuardConfigException` and return `Invalid(e.problem)`.
- A config without a `PresharedKey` returns `NoPresharedKey` (Windscribe needs it).
- `port` = the peer's endpoint port (the user picked it in the generator).
- `dns` = the config's DNS literals, or `listOf(WINDSCRIBE_DNS)` when none.
- `addresses` and `privateKey` come from the interface.
- Do not add values to `ConfigProblem`: a `when` over it in `:sharedUI` must stay exhaustive.

Test `WindscribeImportTest`: a valid sample (made-up 32-byte keys, `Endpoint = yyz-10-wg.example:443`, `DNS = 10.255.255.1`) gives `Ok` with port 443; without `PresharedKey` gives `NoPresharedKey`; `"hello"` gives `Invalid(NO_INTERFACE)`; without DNS falls back to `10.255.255.1`. Commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.WireGuardKeysTest' --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.MullvadApiTest' --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.WindscribeImportTest'
```

## Risks
- kotlinx.serialization on a sealed interface needs `@Serializable` on the interface and each subclass. A computed `kind` (getter, no backing field) is not serialized; keep it that way.
- If `X25519.generatePrivateKey` is missing in this bcprov, use `org.bouncycastle.crypto.params.X25519PrivateKeyParameters(random)` and `.generatePublicKey().encoded`.
