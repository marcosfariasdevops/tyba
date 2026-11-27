---
id: 001.2
title: Provider server lists - model, Mullvad and Windscribe parsers, filter and picks
wave: 001
depends_on: []
---

## Goal
Issue #255 (ADR 0094). Pure code that turns the Mullvad relay list and the Windscribe server list into one `ProviderServer` list, filters it by country or city, and picks the next or a random server. Later plans store the list, connect to it and show it.

## Scope
In: a new file in `:sharedLogic`, package `io.gitlab.marcosfariasdev.tyba.sharedlogic.network`, and its test.
Not in: HTTP, prefs, `TunnelControl`, UI.

## Files
- `sharedLogic/src/commonMain/kotlin/network/ProviderServers.kt` (new)
- `sharedLogic/src/commonTest/kotlin/network/ProviderServersTest.kt` (new)

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step and end each commit message with `Refs #255`. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`); run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` before the last commit. Comments: only `// why:`. KDoc on every public and internal declaration (`:sharedLogic` uses `explicitApi()`, so write `public` explicitly). `sharedLogic/src/commonMain` compiles for the JVM and Android, so `java.*` is fine. JSON: `kotlinx.serialization` is applied. The module has `internal val lenientJson = Json { ignoreUnknownKeys = true }` in package `...sharedlogic.extension` (file `extension/Signing.kt`); import it. Tests: kotlin.test, no mocks, no network.

1. Write `ProviderServers.kt` with exactly these public declarations (other plans rely on them):

```kotlin
public const val MULLVAD_RELAYS_URL: String = "https://api.mullvad.net/public/relays/wireguard/v2"
public const val MULLVAD_PORT: Int = 51820
public const val MULLVAD_DNS: String = "10.64.0.1"
/** Windscribe's list; the path ends in the current Unix time in seconds, a cache breaker. */
public fun windscribeServersUrl(nowMillis: Long): String = "https://assets.windscribe.com/serverlist/mob-v2/1/${nowMillis / 1000}"

@Serializable
public data class ProviderServer(
    val hostname: String,          // unique id; the current server is stored by it
    val countryCode: String,       // lowercase ISO code, e.g. "se"
    val country: String,           // shown name, e.g. "Sweden"
    val city: String,              // shown name, e.g. "Gothenburg"
    val publicKey: String,         // the server's WireGuard public key (base64)
    val ipv4: String,              // endpoint IP literal
    val ipv6: String? = null,
    val premium: Boolean = false,  // Windscribe premium_only region
    val inCountry: Boolean = true, // Mullvad include_in_country
)

@Serializable
public data class ServerFilter(val country: String? = null, val city: String? = null)  // country: lowercase code; city only with a country

public data class ProviderCountry(val code: String, val name: String, val cities: List<String>)

public class ServerListException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

public fun parseMullvadRelays(json: String): List<ProviderServer>
public fun parseWindscribeServers(json: String): List<ProviderServer>
public fun List<ProviderServer>.matching(filter: ServerFilter, freeOnly: Boolean = false): List<ProviderServer>
public fun List<ProviderServer>.countries(): List<ProviderCountry>
public fun List<ProviderServer>.current(hostname: String): ProviderServer?
public fun List<ProviderServer>.next(hostname: String): ProviderServer?
public fun List<ProviderServer>.randomOther(hostname: String, random: Random = Random.Default): ProviderServer?
```

Parsing. Use `lenientJson.parseToJsonElement`, read fields defensively, and throw `ServerListException` when the JSON is not an object of the expected shape (wrap serialization exceptions).
- **Mullvad** (verified shape):
  - `locations` is an object keyed `cc-city` (e.g. `"se-got"`) to `{country, city, latitude, longitude}`.
  - `wireguard.relays[]` entries are `{hostname, location, active, owned, provider, ipv4_addr_in, ipv6_addr_in, public_key, include_in_country, weight}`.
  - Keep relays with `active == true` and a non-blank `ipv4_addr_in` and `public_key`.
  - `countryCode` = `location.substringBefore('-').lowercase()`; `country` and `city` come from `locations[location]`, falling back to the code.
  - `inCountry` = `include_in_country` (default true); `premium` = false.
- **Windscribe** (verified shape):
  - `data[]` regions are `{id, name, country_code, status, premium_only, short_name, groups[]}`.
  - A group (city) is `{id, city, nick, pro, wg_pubkey, wg_endpoint, nodes[]}`; a node is `{hostname, ip, ip2, ip3, weight, health}`.
  - One `ProviderServer` per node that has a non-blank `ip3`. `publicKey` = the group's `wg_pubkey` (shared by its nodes); groups without one are skipped. `ipv4` = `ip3`.
  - `countryCode` = `country_code.lowercase()`, `country` = region `name`, `city` = group `city`.
  - `premium` = `premium_only` is `1` or `true` (accept both).
  - Do not filter on `status` or `health` (not verified).
- Both: drop later duplicates of a hostname.

Picks:
- `matching(filter, freeOnly)` keeps a server when:
  - `!freeOnly || !premium`;
  - and the filter matches: no country, or same `countryCode` and (a city that equals `city`, or no city and `inCountry`).
  - It keeps the list order.
- `countries()` groups by `countryCode`: name from the first server, cities distinct and sorted, countries sorted by name.
- `current(hostname)` is the server with that hostname, else the first, else null.
- `next(hostname)` is round robin: the one after the server with that hostname, wrapping; the first when the hostname is not in the list; null for an empty list.
- `randomOther(hostname, random)` is a random server whose hostname differs, or a random one when none differs; null when empty.

Commit.

2. `ProviderServersTest.kt`, with small inline JSON fixtures written by hand from the shapes above (made-up IPs from 192.0.2.0/24 and keys = base64 of 32 bytes):
   - Mullvad, 4 relays: `se-got-wg-001` (active), `se-sto-wg-002` (active, `include_in_country: false`), `de-fra-wg-001` (active), `se-got-wg-009` (`active: false`).
     - Expect 3 servers, with country "Sweden", city "Gothenburg" and code "se" on the first.
     - `matching(ServerFilter("se"))` excludes `se-sto` (not in country); `matching(ServerFilter("se", "Stockholm"))` includes it.
   - Windscribe, 2 regions: CA with `premium_only: 0`, a Toronto group with 2 nodes (one without `ip3`); DE with `premium_only: 1`, one node.
     - Expect 2 servers, the endpoint `ip3`, the key from the group; DE `premium`.
     - `matching(ServerFilter(), freeOnly = true)` keeps only CA.
   - Garbage JSON (`"hello"`, `{}`) throws `ServerListException`.
   - `next` wraps and starts at the first for an unknown hostname. `randomOther` with `Random(1)` never returns the current server when 2+ exist. `current` falls back to the first. `countries()` is sorted with distinct sorted cities.
   - `windscribeServersUrl(1_700_000_000_123)` ends with `/1700000000`.
   - Commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProviderServersTest'
```

## Risks
- Fields may come as numbers or booleans (`premium_only`, `active`); read each through `JsonPrimitive` and accept both.
- `kotlin.random.Random` is the type for `random` (not `java.util.Random`).
