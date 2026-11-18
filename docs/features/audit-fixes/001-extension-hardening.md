---
id: 001.3
title: Extension hardening - https repos, grants after update, call timeout
wave: 001
depends_on: []
---

## Goal
Audit items 3, 4, 5 (`grill.md`): reject plain-http repos (except localhost), stop an extension update that drops `userDomains` from bricking it, and bound every extension call to 30 s.

## Scope
In: `extension/Repos.kt`, `extension/Runtime.kt` and their tests.
Not in: QuickJS interrupt handlers (a busy-looping script is out of scope), backup restore of repos/grants, UI.

## Files
- `core/src/commonMain/kotlin/extension/Repos.kt`
- `core/src/commonMain/kotlin/extension/Runtime.kt`
- `core/src/commonTest/kotlin/extension/ReposTest.kt`
- `core/src/commonTest/kotlin/extension/RuntimeTest.kt`

## Steps
Context: read `Repos.kt` (`normalizeRepoUrl`, `install`, `addGrant`, `openRuntime`), `Runtime.kt` (`ExtensionRuntime`, `call`, `load`, `requireGrantable`), `ReposTest.kt` (`lib()`, `entry()`, mutable `man`, `url`) and `RuntimeTest.kt` (`fetcher`, `load()`, `manifest()` in `Fixtures.kt`). Package `io.gitlab.marcosfariasdev.tyba.core.extension`, explicit `public`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step. After the last gradle run: `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`.

1. https only (item 3). In `normalizeRepoUrl`, after the protocol check: `if (url.protocol.name == "http" && url.host !in setOf("localhost", "127.0.0.1")) throw ExtensionRejected("repo url must be https")`. In `ReposTest.normalizes` replace the `http://a.b` assertion with: `assertFailsWith<ExtensionRejected> { normalizeRepoUrl("http://a.b/x/y.json") }`, `assertEquals("http://localhost:8080/x.json", normalizeRepoUrl("http://localhost:8080/x.json"))`, `assertEquals("http://127.0.0.1/r/index.json", normalizeRepoUrl("http://127.0.0.1/r"))`.
2. Grants after update (item 4). In `Library.openRuntime` pass `if (verified.manifest.userDomains) dao.grantsOf(extensionId) else emptyList()`. Stored grants stay in the DB (they come back if a later version restores `userDomains`). Test `ReposTest.updateDroppingUserDomainsStillLoads`: trust, `man = manifest(userDomains = true)`, install approved, `addGrant("test.ext", "video.example.org")`, `man = manifest()`, install approved again, then `l.openRuntime("test.ext")!!.use { assertEquals(0, it.uploads("x").items.size) }`.
3. Call timeout (item 5). In `Runtime.kt`:
   - `public const val CALL_TIMEOUT_MILLIS: Long = 30_000`.
   - The private constructor also takes `private val dispatcher: CoroutineDispatcher` and `private val callTimeoutMillis: Long`; `load(...)` gets a last parameter `callTimeoutMillis: Long = CALL_TIMEOUT_MILLIS` and passes both.
   - In `call()`:
     ```kotlin
     // why: runs on the runtime's dispatcher so the timeout uses real time, also under runTest's virtual clock
     val out = withContext(dispatcher) { withTimeoutOrNull(callTimeoutMillis) { js.evaluate<String>(...) } }
         ?: throw ExtensionRejected("${manifest.id}.$fn timed out")
     ```
     Keep the existing bad-data handling.
   - Tests in `RuntimeTest`: a bundle `globalThis.extension = { async search() { await http.get("https://example.org/hang"); return { items: [] }; }, async feed() { return new Promise(() => {}); } };`, a fetcher that calls `awaitCancellation()`, `ExtensionRuntime.load(VerifiedExtension(manifest(), HANG), hangFetcher, MemoryStore(), callTimeoutMillis = 200)`. `search("x")` throws `ExtensionRejected` with message `"test.ext.search timed out"`; `feed()` throws (any exception: QuickJS may report the dead promise itself) instead of hanging. Wrap each in `withContext(Dispatchers.Default) { withTimeout(5_000) { ... } }` so a regression fails instead of hanging the suite.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ReposTest*' --tests '*RuntimeTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:compileKotlinJvm
```

## Risks
- Repos already trusted over plain http (non-localhost) now fail on refresh in Extension settings; the user re-adds them over https. Intended.
- If `js.evaluate` ignores cancellation for a pending host call, `withTimeoutOrNull` cannot return; the hang test catches that. Report it rather than adding an interrupt handler (out of scope).
- After a timeout the JS context may hold a dangling promise; callers already `close()` runtimes via `use {}`.
