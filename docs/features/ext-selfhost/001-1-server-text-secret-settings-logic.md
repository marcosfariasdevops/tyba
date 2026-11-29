---
id: 001.1
title: "#323 logic: server, text and secret setting types, API 1.33.0, storage, backup and harness"
wave: 001
depends_on: []
---

## Goal
Issue #323, ADR 0121 (`docs/adr/0121-server-text-and-secret-settings.md`, read it first; it extends ADR 0005 and ADR 0086). This plan adds everything below the UI for three new manifest setting types, `server`, `text` and `secret`, and moves the extension API from 1.32.0 to 1.33.0:
- the API constants and version;
- manifest validation;
- normalising a `server` value and granting its host;
- storing `secret` values on the device only, so they leave it only in encrypted backups;
- the harness `--setting` flag for `record` and `replay`.

Plan 002.1 builds the settings screen on top of this and closes #323. This plan must **not** close #323.

## Scope
In scope:
- `extension-api`:
  - add the constants `SETTING_SERVER = "server"`, `SETTING_TEXT = "text"` and `SETTING_SECRET = "secret"`;
  - add KDoc for the three types;
  - change `API_VERSION` to `"1.33.0"`.
- `Compat.kt` (`requireLoadable`). All five of `choice`, `toggle`, `server`, `text` and `secret` need a `title`. Also:
  - `server`, `text` and `secret` need `minApi >= 1.33.0`;
  - `server` needs `userDomains: true`;
  - a `server` default must normalise;
  - a `secret` has no default.
- A new `ServerSetting.kt` with:
  - URL normalisation;
  - the private-network host test;
  - the cleartext test;
  - the grants that `server` values make.
- `Runtime.kt` and `Http.kt`:
  - `settings.get` returns the normalised `server` URL. A value that does not normalise reads as null;
  - a `server` value's host is allowed. A dotted DNS name is matched like a grant (the host and its subdomains). An IPv4 or IPv6 literal or a single-label name is matched exactly;
  - nothing is added to `grants.domains`.
- `Settings.kt`:
  - a device-scoped secret pref family `device.ext.<id>.secret.<key>`;
  - `Library.extensionSettings` reads secret-typed specs from it.
- `BackupTables.kt`: secret keys belong to the Secrets section and travel in `BSecrets`. They are never in plain backups, and sync already skips `device.` keys.
- The harness:
  - `replay` accepts `--setting=<key>=<value>`, and those values override the recorded ones;
  - `record` does not save `secret` values into the recording;
  - CLI-given settings are checked against the manifest. An unknown key, or a `server` value that does not normalise, is an error.
- ADR 0121, text only, two edits: the harness flag form (`--setting=key=value`, matching the harness's other options), and loopback added to the private-host list.

Out of scope:
- any Compose/UI change (plan 002.1);
- `ExtensionPage.kt` and any `strings_*.xml`;
- `Trust.kt`, `Repos.kt` and `Startup.kt` (plan 002.2 edits them in the next wave);
- `docs/adr/README.md`. Add no ADR;
- deleting secrets on uninstall.

## Files
- `extension-api/src/commonMain/kotlin/Api.kt`
- `sharedLogic/src/commonMain/kotlin/extension/Compat.kt`
- `sharedLogic/src/commonMain/kotlin/extension/ServerSetting.kt` (new)
- `sharedLogic/src/commonMain/kotlin/extension/Runtime.kt` (`ExtensionRuntime.load` only)
- `sharedLogic/src/commonMain/kotlin/extension/Http.kt` (`AllowlistedHttp`)
- `sharedLogic/src/commonMain/kotlin/extension/Settings.kt`
- `sharedLogic/src/commonMain/kotlin/library/BackupTables.kt` (`backupSectionOf`, `BSecrets`, `secrets()`)
- `sharedLogic/src/commonTest/kotlin/extension/ApiV16Test.kt` … `ApiV32Test.kt` (version asserts only)
- `sharedLogic/src/commonTest/kotlin/extension/ChatTest.kt` (line 73 only)
- `sharedLogic/src/commonTest/kotlin/extension/ApiV33Test.kt` (new)
- `sharedLogic/src/commonTest/kotlin/extension/ServerSettingTest.kt` (new)
- `sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt`
- `sharedLogic/src/commonTest/kotlin/library/PrefRoutingTest.kt`
- `sharedLogic/src/commonTest/kotlin/library/EncryptedBackupTest.kt`
- `harness/src/main/kotlin/Main.kt`
- `harness/src/main/kotlin/Harness.kt`
- `harness/src/test/kotlin/HarnessTest.kt`
- `docs/adr/0121-server-text-and-secret-settings.md` (two text edits, see step 9)

## Steps
Packages: `io.gitlab.marcosfariasdev.tyba.extensionapi` (extension-api) and `io.gitlab.marcosfariasdev.tyba.sharedlogic.extension` / `.library` (sharedLogic). Source directories omit the package prefix (an ArchitectureTest rule).

1. **API 1.33.0 (`Api.kt`).**
   - Set `public const val API_VERSION: String = "1.33.0"`.
   - Next to `SETTING_REGION`, `SETTING_CHOICE` and `SETTING_TOGGLE`, add `public const val SETTING_SERVER: String = "server"`, `SETTING_TEXT = "text"` and `SETTING_SECRET = "secret"`. The module uses `explicitApi()`, so keep `public` and the types.
   - Above `SettingSpec`, keep the existing `// why:` line and add KDoc for the 1.33.0 types:
     - `server`: an http(s) URL with an optional port and path. Only with `userDomains`. `settings.get` returns it normalised. Its host is allowed for the extension's requests, exactly for an IP literal or a single-label name.
     - `text`: one plain line.
     - `secret`: masked input. Stored on the device, only in encrypted backups (ADR 0086). It may not have a `default`.
     - The extension reads all three and never writes them.

   Then bump the version asserts the way commit f4089aba did:
   - In `ApiV16Test` … `ApiV32Test` and in `ChatTest` (line 73), every `assertFailsWith<ExtensionRejected> { requireLoadable(manifest(minApi = "1.33.0")) }` becomes `"1.34.0"`.
   - In `ApiV28Test`, `ApiV29Test`, `ApiV30Test`, `ApiV31Test` and `ApiV32Test`, `assertEquals("1.32.0", API_VERSION)` becomes `"1.33.0"`.
   - Leave every `requireLoadable(manifest(minApi = "1.3x.0"))` that must pass unchanged.

   Commit: `feat(extension-api): API 1.33.0 server, text and secret settings`.
2. **`ServerSetting.kt` (new, sharedLogic `extension`).** Pure functions, no Library:
   - `public fun normalizeServerUrl(input: String): String`. Parse `input.trim()` with `java.net.URI`; catch `URISyntaxException` only and throw `ExtensionRejected("bad server address")`. Then:
     - the scheme must be `http` or `https` (case-insensitive). A missing scheme is rejected;
     - `userInfo` must be null;
     - `host` must be non-null.
     - Lowercase the host. For validation, strip `[` `]`. The host must be one of:
       - an IP literal (`isIpLiteral`, internal in `sharedlogic.network`);
       - a valid DNS name (`runCatching { requireDomain(it) }.isSuccess`; `requireDomain` is public in `Trust.kt`; do not edit `Trust.kt`);
       - a single label matching `[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?`.
     - The port is -1 or 1..65535. Drop 80 for http and 443 for https.
     - The path is `rawPath.trimEnd('/')`. Drop the query and the fragment.
     - Return `"$scheme://$host$port$path"`, keeping the brackets for IPv6, e.g. `http://[fd00::5]:8096`. `HTTP://NAS:8096/jf/` becomes `http://nas:8096/jf`.
   - `internal fun serverHost(normalizedUrl: String): String`: the host, lowercase, without IPv6 brackets.
   - `public fun isPrivateNetworkHost(host: String): Boolean`. Work on `h` = the host lowercased, with brackets and a trailing dot removed.
     - If `isIpLiteral(h)`, take `InetAddress.getByName(h)`; for a literal it does no DNS lookup. The host is private when the address is site-local (RFC 1918), link-local (169.254/16, fe80::/10) or loopback, or is IPv6 with `(address[0] and 0xfe) == 0xfc` (fc00::/7).
     - Otherwise the host is private when `'.' !in h`, `h == "localhost"`, or `h.endsWith(".local")`.
   - `public fun sendsSecretInClear(serverUrl: String): Boolean`: the scheme is `http` and the host is not private. A value that does not normalise returns false; the UI's own validation reports it.
   - `internal data class ServerGrants(val domains: List<String>, val exact: List<String>)`.
   - `internal fun serverGrants(m: Manifest, picked: Map<String, String>): ServerGrants`. Empty unless `m.userDomains`. For each spec of type `SETTING_SERVER` with a value in `picked`, take `serverHost(value)`:
     - an IP literal or a name without a dot (other than `localhost`) goes to `exact`;
     - otherwise it goes to `domains`.
   - `internal fun normalizedSettings(m: Manifest, picked: Map<String, String>): Map<String, String>`: `picked` with every `server` value replaced by `normalizeServerUrl(value)`. Drop a value that fails, and every `server` value when `!m.userDomains`.

   KDoc each function, citing ADR 0121.
3. **`Http.kt`.** Change the signature to `public class AllowlistedHttp(private val domains: List<String>, private val exactHosts: List<String> = emptyList(), private val inner: HttpFetcher)`. `exactHosts` sits *before* `inner`, so the existing trailing-lambda calls `AllowlistedHttp(domains) { req -> ... }` in `TrustTest.kt` still compile. The check becomes:

   ```kotlin
   if (!isAllowed(url, domains) && !(url.protocol.name in setOf("http", "https") && url.host.lowercase().removeSurrounding("[", "]").trimEnd('.') in exactHosts)) throw ExtensionRejected(...)
   ```

   Keep the same message. Redirects are checked by the same line, as before.
4. **`Runtime.kt` (`ExtensionRuntime.load`).**
   - After `val picked = defaults + settings.filterKeys { it in declared }`, wrap the value: `val picked = normalizedSettings(ext.manifest, defaults + settings.filterKeys { it in declared })`.
   - Then `val server = serverGrants(ext.manifest, picked)`, `val allowed = ext.manifest.domains + grants + server.domains` and `val guarded = AllowlistedHttp(allowed, server.exact, http)`.
   - `grants` (what JS sees as `grants.domains`) stays the user grants only.
   - Pass `allowed` to the `ExtensionRuntime` constructor as today, so a chat socket may use a dotted server host. Exact hosts are not used for chat.
5. **`Compat.kt` (`requireLoadable`).** Import the new constants. In the `m.settings.forEach { s -> ... }` block:
   - Title: replace `setOf(SETTING_CHOICE, SETTING_TOGGLE)` with a private `TITLED = setOf(SETTING_CHOICE, SETTING_TOGGLE, SETTING_SERVER, SETTING_TEXT, SETTING_SECRET)`.
   - If `s.type in setOf(SETTING_SERVER, SETTING_TEXT, SETTING_SECRET) && semver(m.minApi) < semver("1.33.0")`, reject with `"${m.id}: setting ${s.key} is a ${s.type}, which needs API 1.33.0"`.
   - A `SETTING_SERVER` with `!m.userDomains` is rejected with `"${m.id}: server ${s.key} needs userDomains"`.
   - A `SETTING_SERVER` whose `default` is not null must pass `normalizeServerUrl`. Otherwise reject with `"${m.id}: server ${s.key} default is not an http(s) address"`.
   - A `SETTING_SECRET` with a `default` is rejected with `"${m.id}: secret ${s.key} cannot have a default"`.
   - A type this host does not know is still skipped; do not reject it.
6. **`Settings.kt` (secret storage).**
   - Add `public fun extensionSecretKey(extensionId: String, key: String): String = "${DEVICE_PREFIX}ext.$extensionId.secret.$key"`.
   - Add `public fun extensionSecretPref(extensionId: String, key: String): Pref<String?> = optionalStringPref(extensionSecretKey(extensionId, key), PrefScope.DEVICE)`. Put a `// why:` comment on it: the value must not sync or reach a plain backup (ADR 0086, 0121).
   - Add `public fun isExtensionSecretKey(key: String): Boolean`, matching `device\.ext\.[a-z0-9][a-z0-9.-]{0,63}\.secret\.[a-z][a-zA-Z0-9]{0,31}`.
   - Change `Library.extensionSettings(m)` so each spec reads `extensionSecretKey` when `s.type == SETTING_SECRET`, and `extensionSettingKey` otherwise.
   - `Repos.kt` `openRuntime` already calls `extensionSettings`; do not edit `Repos.kt`.
   - Register the new family in `PrefRegistry.kt`: add `"SettingsKt.extensionSecretPref"` to `CoreFamilies` and `extensionSecretPref(SAMPLE_ID, "password")` to `AllPrefs` next to `extensionSettingPref(...)`, with its import.
7. **`BackupTables.kt` (ADR 0086 Secrets).**
   - In `backupSectionOf`, the first branch becomes `key in PROXY_LOGIN_KEYS || key in LOCK_KEYS || isExtensionSecretKey(key) -> BackupSection.SECRETS`.
   - Add `val extensionSecrets: Map<String, String> = emptyMap()` to `BSecrets`. The default keeps old files readable.
   - The `secrets()` export adds `extensionSecrets = settings.filter { isExtensionSecretKey(it.key) }.associate { it.key to it.value }`.
   - The restore lambda adds `for ((k, v) in s.extensionSecrets) if (isExtensionSecretKey(k)) db.settings().put(Setting(k, v))`. The backup wins for the keys it holds, other keys stay, as for the rest of Secrets.
   - Update the KDoc of `backupSectionOf` and `BSecrets` to mention extension secrets.
   - Tests:
     - In `PrefRoutingTest.eachPrefIsInTheSectionItBelongsTo`, assert `BackupSection.SECRETS == backupSectionOf(extensionSecretKey(SAMPLE_ID, "password"))`.
     - In `EncryptedBackupTest`, add `anExtensionSecretTravelsOnlyInAnEncryptedBackup`. Put `Setting(extensionSecretKey("e", "password"), "pw")` in the source library.
       - A restore of `exportBackup(DEFAULT_BACKUP_SECTIONS)` (plain) leaves it null on the destination.
       - A restore of `exportBackup(all, pw, fast)` with Secrets gives `"pw"`.
       - Also assert that `extensionSettingKey("e", "password")` is never written.

   Commit: `feat(backup): extension secrets travel only in encrypted backups`.
8. **Tests for steps 2–6.**
   - `ServerSettingTest` (new, `sharedLogic/src/commonTest/kotlin/extension`).
     - `normalizeServerUrl` cases:
       - `HTTP://NAS:8096/` gives `http://nas:8096`;
       - `https://jf.example.com:443/base/?x=1#f` gives `https://jf.example.com/base`;
       - `http://192.168.1.10:8096` stays the same;
       - `http://[FD00::5]:8096/` gives `http://[fd00::5]:8096`.
     - Rejections: `nas:8096`, `ftp://nas`, `http://u:p@nas`, `http://a_b`, `http://nas:0` and `""`.
     - `isPrivateNetworkHost`:
       - true: `10.1.2.3`, `172.16.0.1`, `192.168.1.10`, `169.254.1.1`, `fd00::1`, `fe80::1`, `127.0.0.1`, `nas` and `tv.local`;
       - false: `8.8.8.8`, `2001:db8::1` and `media.example.com`.
     - `sendsSecretInClear`: true for `http://media.example.com`; false for `https://media.example.com` and `http://192.168.1.10:8096`.
     - `AllowlistedHttp(emptyList(), listOf("nas", "fd00::5")) { HttpResponse(it.url, 200, emptyMap(), "") }`:
       - allows `http://nas:8096/x` and `http://[fd00::5]:8096/x`;
       - refuses `http://x.nas/` and `http://nas.evil.com/`.
   - `ApiV33Test` (new). Follow `ApiV32Test`'s shape and use the `manifest(...)` fixture from `Fixtures.kt`.
     - `minApi()`:
       - `assertEquals("1.33.0", API_VERSION)`;
       - `requireLoadable(manifest(minApi = "1.33.0", userDomains = true))` passes;
       - `manifest(minApi = "1.34.0")` is rejected.
     - Gating:
       - a `server` with `minApi = "1.32.0"` is rejected;
       - a `server` without `userDomains` is rejected;
       - a `secret` with a default is rejected;
       - a `text` without a title is rejected;
       - an unknown type `"color"` still loads.
     - A runtime test with a bundle whose `search(q)` returns `settings.get(q)` as the item id, as in `SettingsApiTest`. Use a manifest with `userDomains = true`, `minApi = "1.33.0"` and settings server/text/secret.
       - `settings = mapOf("server" to "HTTP://NAS:8096/", "user" to "alice", "password" to "pw")` reads `http://nas:8096`, `alice` and `pw`;
       - `server = "ftp://x"` reads `null`.
     - A runtime test where the bundle does `http.get(settings.get("server") + "/System/Info")`, with a fake `HttpFetcher` that records URLs:
       - the request reaches `http://nas:8096/System/Info`;
       - a bundle fetching `http://other.lan/` is refused;
       - `grants.domains` is `[]`.
     - A Library test with `testLibrary()`:
       - put `Setting(extensionSecretKey(m.id, "password"), "pw")` and `Setting(extensionSettingKey(m.id, "user"), "alice")`;
       - assert `lib.extensionSettings(m) == mapOf("user" to "alice", "password" to "pw")`;
       - a value under `extensionSettingKey(m.id, "password")` is ignored.

   Commit: `feat(extensions): server settings grant their host`. This step may be folded into the commits of steps 2–6.
9. **Harness.**
   - `Harness.kt`:
     - Add `internal fun checkedSettings(m: Manifest, settings: Map<String, String>): Map<String, String>`. Every key must be a declared setting; otherwise `throw IllegalArgumentException("${m.id} declares no setting $k")`. Each `server` value must pass `normalizeServerUrl`, whose `ExtensionRejected` propagates. Return the map unchanged; the runtime normalises.
     - `record(...)` stores `settings = settings.filterKeys { k -> ext.manifest.settings.none { it.key == k && it.type == SETTING_SECRET } }` in the `Recording`, while the live runtime still gets every setting.
     - `replay(ext, rec, settings: Map<String, String> = emptyMap())` loads the runtime with `rec.settings + settings`.
   - `Main.kt`:
     - Factor the existing `--setting=` parsing into a private `settingsOf(opts: List<String>): Map<String, String>`. Keep the parse: key = text between the first and second `=`; value = everything after the second `=`.
     - `record` calls `checkedSettings(ext.manifest, settings)` before recording. After writing, when a secret was left out, print `secret setting(s) <keys> not saved; pass them to replay with --setting=<key>=<value>`.
     - `replay` takes leading `--setting=` options: `replay [--setting=<key>=<value>]... <ext-dir>...`. `replayAll(dirs, settings)` passes `checkedSettings(ext.manifest, settings)` to every `replay`. Settings are per manifest, so call `checkedSettings` per dir.
     - Update `USAGE` for both commands. Never print a setting's value.
   - `HarnessTest`, three new tests:
     - `aSecretSettingStaysOutOfTheRecordingAndReplayTakesIt`. Use a manifest with a `secret` setting `password` whose bundle sends it in a header or query. Record with it; `rec.settings` lacks `password`. `replay(ext, rec)` fails with `ReplayFailure`; `replay(ext, rec, mapOf("password" to "pw"))` passes.
     - `aServerSettingGrantsItsHostWhileRecording`. Use a manifest with `userDomains = true`, `domains = []`, `minApi = "1.33.0"` and a `server` setting. `record(..., settings = mapOf("server" to "http://nas:8096"))` against a fake live fetcher succeeds and records `http://nas:8096/...`.
     - `checkedSettingsRefusesUnknownKeysAndBadServers`.
   - **ADR 0121, text only.**
     - Change "The harness takes settings as `--setting key=value` for `record` and `replay`." to "The harness takes settings as `--setting=key=value` for `record` and `replay`; `record` leaves `secret` values out of the recording, so `replay` is given them the same way."
     - In the cleartext bullet, add "loopback" to the parenthetical list.
     - Touch no other ADR and not `docs/adr/README.md`.

   Commits: `feat(harness): settings for replay, secrets stay out of recordings` and `docs(adr): 0121 harness flag and loopback`.
10. Run `./gradlew spotlessApply` before each commit. Use Conventional Commits headers. Do **not** write `Closes #323` in any commit here (plan 002.1 closes it).

## Acceptance
```sh
./gradlew :sharedLogic:jvmTest --tests '*ApiV16Test' --tests '*ApiV17Test' --tests '*ApiV18Test' --tests '*ApiV19Test' --tests '*ApiV20Test' --tests '*ApiV21Test' --tests '*ApiV22Test' --tests '*ApiV23Test' --tests '*ApiV24Test' --tests '*ApiV25Test' --tests '*ApiV26Test' --tests '*ApiV27Test' --tests '*ApiV28Test' --tests '*ApiV29Test' --tests '*ApiV30Test' --tests '*ApiV31Test' --tests '*ApiV32Test' --tests '*ApiV33Test' --tests '*ChatTest'
./gradlew :sharedLogic:jvmTest --tests '*ServerSettingTest' --tests '*SettingsApiTest' --tests '*StringsApiTest' --tests '*AllowlistTest' --tests '*RuntimeTest' --tests '*PrefTest' --tests '*PrefRoutingTest' --tests '*EncryptedBackupTest'
./gradlew :harness:test --tests '*HarnessTest'
./gradlew :testing:jvmTest --tests '*ArchitectureTest'
./gradlew spotlessCheck
./gradlew :extension-api:detektMainJvm :extension-api:detektTestJvm
./gradlew :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
./gradlew :harness:detektMain :harness:detektTest
grep -q 'API_VERSION: String = "1.33.0"' extension-api/src/commonMain/kotlin/Api.kt
! grep -rq 'assertEquals("1.32.0", API_VERSION)' sharedLogic/src/commonTest/kotlin/extension
grep -q 'SettingsKt.extensionSecretPref' sharedLogic/src/commonTest/kotlin/library/PrefRegistry.kt
grep -q -- '--setting=key=value' docs/adr/0121-server-text-and-secret-settings.md
```

## Risks
- **IPv6 in the Ktor `Url`.** Whether `Url("http://[fd00::5]:8096").host` keeps the brackets depends on the Ktor version. The check strips brackets on both sides, and `ServerSettingTest` must prove that an IPv6 server is reachable.
- **`InetAddress.getByName` must only see literals.** Guard it with `isIpLiteral`, or it would make a DNS query.
- **Detekt.** Catch `URISyntaxException` specifically. A broad catch needs `@Suppress("TooGenericExceptionCaught")`, a `why:` comment and a rethrow of `CancellationException`. Prefer `runCatching` for the boolean helpers.
- **`AllowlistedHttp` parameter order.** `exactHosts` must come before `inner`. Otherwise the trailing lambdas in `TrustTest.kt` (`AllowlistTest`) stop compiling.
- **`PrefTest.everyDeclaredPrefIsListedAndScoped` and `PrefRegistry`.** It fails if `extensionSecretPref` is not registered as a family.
- **Hosts that resolve to a LAN address.** `PublicOnlyDns` still drops local addresses for a dotted public-looking name (e.g. `nas.home`). Only IP literals, single labels and the local suffixes reach the LAN. This is intended (ADR 0121), not a bug to fix here.
- **Sibling plans own other files.** Plans 002.1 and 002.2 (next wave) edit `ExtensionPage.kt`, `ExtensionSettings.kt`, `Trust.kt`, `Repos.kt` and `Startup.kt`; leave them untouched.
- **`ANDROID_HOME`.** If the worktree has no `local.properties`, run `export ANDROID_HOME=$HOME/.local/opt/android-sdk` before Gradle.
