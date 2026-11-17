---
id: 002.5
title: Extension repos, installs, grants and persistent runtimes
wave: 002
depends_on: [001.1]
---

## Goal
Persist what step 3 only did in memory: add a repo with trust-on-first-use, install/update/uninstall its signed extensions (re-approval when domains grow), user-granted domains (ADR 0005), a DB-backed `ExtensionStore`, and `openRuntime(id)` for feed refresh.

## Scope
In: `extension/Repos.kt`, edits to `library/ExtensionDao.kt` (owned here in wave 2), `extension/ReposTest.kt`.
Not in: the daily index update check (later), UI (003.5), `file://` repos (the harness covers local repos). No source code of any extension enters this repo (AGENTS.md); tests use a tiny inline JS bundle as `RuntimeTest` does.

## Files
- `core/src/commonMain/kotlin/extension/Repos.kt`
- `core/src/commonMain/kotlin/library/ExtensionDao.kt`
- `core/src/commonTest/kotlin/extension/ReposTest.kt`

## Steps
Context: `Repos.kt` is in package `io.gitlab.marcosfariasdev.tyba.core.extension` (dir `core/src/commonMain/kotlin/extension/`). Read `Signing.kt`, `Compat.kt`, `Runtime.kt` and `Http.kt` first: you reuse `parseIndex`, `RepoIndex`, `IndexEntry`, `decodeKey`, `fingerprint`, `checkRepoKey`/`KeyCheck`, `verifyExtension`, `domainsNeedingApproval`, `requireGrantable`, `ExtensionRejected`, `ExtensionStore`, `ExtensionRuntime.load(ext, http, store, grantedDomains)`, `lenientJson` (internal). From 001.1 (package `...core.library`): `Library(db, http, extensionHttp, scope, clock)`, entities `Repo(url, publicKey, addedAtMillis)`, `InstalledExtension(id, repoUrl, name, version, manifest, code, signature, installedAtMillis)` (manifest/code are the exact downloaded text; signature is base64), `Grant`, `StoredValue`, `db.extensions()` (`ExtensionDao`). Test fixtures: `Keys` and `manifest(...)` in `core/src/commonTest/kotlin/extension/Fixtures.kt`, `testLibrary(http = HttpClient(MockEngine {…}) { expectSuccess = true })` in package `...core.library`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. `ExtensionDao.kt`: add `@Query("SELECT * FROM extensions WHERE repoUrl = :repoUrl") suspend fun installedFrom(repoUrl: String): List<InstalledExtension>` and `@Query("SELECT domain FROM grants WHERE extensionId = :extensionId ORDER BY domain") suspend fun grantsOf(extensionId: String): List<String>`. Keep existing methods.
2. `Repos.kt`:
   - `public fun normalizeRepoUrl(input: String): String` - trim, prepend `https://` without a scheme, http(s) only, append `/index.json` unless the path ends in `.json`.
   - `public data class RepoPreview(val url: String, val index: RepoIndex, val key: KeyCheck)`; `public suspend fun Library.previewRepo(input: String): RepoPreview` - GET the index with `http`, `parseIndex`, `decodeKey(index.publicKey)`, `checkRepoKey(pinned = db.extensions().repo(url)?.publicKey?.let(::decodeKey), presented)`.
   - `public suspend fun Library.trustRepo(preview: RepoPreview)` - `Mismatch` -> throw `ExtensionRejected("repo key changed; remove and re-add the repo")` (ADR 0003); `FirstUse` -> insert `Repo(url, publicKey, clock())`; `Trusted` -> no-op.
   - `public fun Repo.fingerprint(): String = fingerprint(decodeKey(publicKey))`.
   - `public sealed interface InstallResult { data object Installed; data class NeedsApproval(val domains: Set<String>) }`.
   - `public suspend fun Library.install(repoUrl: String, entry: IndexEntry, approved: Boolean = false): InstallResult` - repo must be trusted (in DB) else `ExtensionRejected`; resolve `entry.manifest`/`entry.bundle` against the index URL (`URLBuilder(repoUrl).takeFrom(rel).buildString()`), download **raw bytes** (`http.get(u).readRawBytes()`: the signature covers bytes), `verifyExtension(decodeKey(repo.publicKey), manifestBytes, bundleBytes, entry.signature)`; `newDomains = domainsNeedingApproval(installedManifest, verified.manifest)` (for a first install that is every domain); if non-empty and not `approved` return `NeedsApproval(newDomains)` without saving; else upsert `InstalledExtension(id = manifest.id, repoUrl, name, version, manifest = manifestBytes.decodeToString(), code = bundle text, signature = entry.signature, installedAtMillis = clock())`. Reject an id already installed from a different repo.
   - `public suspend fun Library.uninstall(id: String)`, `public suspend fun Library.removeRepo(url: String)` (FK cascade removes its extensions).
   - `public fun InstalledExtension.parsedManifest(): Manifest = lenientJson.decodeFromString(manifest)`.
   - `public fun normalizeDomain(input: String): String` - lowercase, strip scheme, path, port and trailing dot. `public suspend fun Library.addGrant(extensionId: String, input: String)` - extension must be installed; `requireGrantable(parsedManifest(), domain)`; `addGrants`. `public suspend fun Library.removeGrant(extensionId: String, domain: String)`.
   - `internal class DbExtensionStore(…) : ExtensionStore` - preloaded `MutableMap` from `storeOf(id)`; `get` reads the map; `set` updates the map and persists with `scope.launch(writes) { putStore/removeStore }` where `private val writes = Dispatchers.IO.limitedParallelism(1)` keeps writes in order. (`ExtensionStore` is non-suspend and is called from the JS thread.)
   - `public suspend fun Library.openRuntime(extensionId: String): ExtensionRuntime?` - null when not installed; re-verify the stored manifest/code against the repo's pinned key and stored signature (`verifyExtension`), then `ExtensionRuntime.load(verified, extensionHttp, DbExtensionStore(...), grantedDomains = grantsOf(id))`. Caller closes it.
3. `ReposTest.kt` (package `...core.extension`; import `testLibrary` from `...core.library`): a `MockEngine` serving `https://repo.test/index.json`, `m.json` and `b.js` signed with `Keys()`; bundle `globalThis.extension = { async uploads(id) { store.set("seen", id); return { items: [] }; } };`. Cases: preview -> FirstUse with the fingerprint, trust, preview again -> Trusted; a different key -> Mismatch and `trustRepo` throws; install -> NeedsApproval(domains) then approved -> installed; update with a new domain -> NeedsApproval({new}); tampered bundle -> `ExtensionRejected`; grant on a non-`userDomains` manifest throws, on a `userDomains` one is stored and normalized (`https://Video.Example.org/path` -> `video.example.org`); `openRuntime(...).uploads("x")` works and `store.set` lands in `extension_store` (read it back via a fresh `openRuntime` after the write completes: with `testLibrary`'s `Dispatchers.Unconfined` scope it is immediate, else use `storeOf`); `removeRepo` removes its extensions.
4. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.extension.ReposTest'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- Security boundary: signatures must be checked over the downloaded bytes, never over re-encoded text; re-verify on every `openRuntime`.
- Index/manifest/bundle hosts are the repo's, not the extension's allowlist: fetch them with `Library.http`, and extension traffic only through `extensionHttp` + `AllowlistedHttp` (inside `ExtensionRuntime.load`).
- Grants survive uninstall by design (no FK); reinstalling restores them.
