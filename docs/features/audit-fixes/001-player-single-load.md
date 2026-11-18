---
id: 001.2
title: PlayerController - one load at a time
wave: 001
depends_on: []
---

## Goal
Audit item 2 (`grill.md`): `next()`, `previous()` and engine events start loads outside `loadJob`, so an older load can finish last and play the wrong item. Route every load through one path that cancels the previous load.

## Scope
In: `player/Controller.kt`, `ControllerTest.kt`.
Not in: UI, engines, queue logic. Public API unchanged: `open(item)`, `suspend play(item)`, `suspend next()`, `suspend previous()`, `suspend close()` keep their signatures (UI calls `scope.launch { controller.next() }`; tests call `c.play(...)` and expect the item loaded when it returns).

## Files
- `core/src/commonMain/kotlin/player/Controller.kt`
- `core/src/commonTest/kotlin/player/ControllerTest.kt`

## Steps
Context: read `Controller.kt` (`open`, `play`, `start`, `next`, `previous`, `close`, `onEvent`, `loadJob`) and `ControllerTest.kt` (`setup()`, `until {}`, `extensionItemSegments` shows how to install a signed test extension with `Keys`, `manifest()`, `Repo`, `InstalledExtension`). Package `io.gitlab.marcosfariasdev.tyba.core.player`, explicit `public`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step. After the last gradle run: `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`.

1. In `PlayerController`:
   ```kotlin
   /** The only way a load starts: cancels the previous one, so the last request wins. */
   private fun launchLoad(block: suspend () -> Unit): Job {
       loadJob?.cancel()
       return scope.launch { block() }.also { loadJob = it }
   }
   public fun open(item: PlayItem) { launchLoad { start(item, push = true) } }
   public suspend fun play(item: PlayItem): Unit = launchLoad { start(item, push = true) }.join()
   public suspend fun next() { launchLoad { library.takeNext()?.let { start(it, push = true) } }.join() }
   public suspend fun previous() {
       val np = _nowPlaying.value ?: return
       if (engine.state.value.positionMillis > RESTART_MILLIS || played.isEmpty()) return seekTo(0)
       launchLoad { library.playNext(np.item); start(played.removeLast(), push = false) }.join()
   }
   ```
   `takeNext()` runs inside the job, so a later `open()` also cancels a `next()` still reading the queue. `onEvent` keeps calling `next()`/`previous()`. `close()` keeps `loadJob?.cancel()`. No other direct `start(...)` call may remain.
2. Test `ControllerTest.laterOpenWinsOverSlowNext`:
   - `val gate = CompletableDeferred<Unit>()`, `var fetched = false`; `val l = testLibrary(extensionHttp = HttpFetcher { req -> if (req.url.endsWith("/b")) { fetched = true; gate.await() }; HttpResponse(req.url, 200, emptyMap(), "") })`; `val e = FakeEngine()`; `val c = PlayerController(l, e, backgroundScope)`.
   - Install extension `slow.ext` like `extensionItemSegments` (`manifest().copy(id = "slow.ext", capabilities = setOf(Capability.STREAMS))`; default domains include `example.org`) with bundle `globalThis.extension = { async streams(id) { await http.get("https://example.org/" + id); return { streams: [{ url: "https://e/" + id + ".mp4", kind: "progressive" }] }; } };`
   - `l.enqueue(PlayItem("slow.ext", "b", ContentType.VIDEO, "Tb", "https://e/b"))`; `backgroundScope.launch { c.next() }`; `until { fetched }`.
   - `c.open(rss("c"))`; `until { c.nowPlaying.value?.let { it.item.itemId == "c" && !it.loading } == true }`.
   - `gate.complete(Unit)`; `withContext(Dispatchers.Default) { delay(300) }`; assert `c.nowPlaying.value!!.item.itemId == "c"` and `e.loaded.none { it.url == "https://e/b.mp4" }` and `e.loaded.last().url == "https://x/c.mp3"`.
   - Check it fails on the old code (revert step 1 locally, run, restore) before committing.
3. Existing ControllerTest cases (and `ManagerTest.watcher`, which calls `c.play`) must pass unchanged, except `ControllerTest.extensionItemSegments`: once `play` joins a job on the test scope, `fetchSegments`' `withTimeoutOrNull(10_000)` runs on virtual time and fires at once. Change only that test so its controller's scope runs on real time (e.g. a `CoroutineScope(Dispatchers.Default + Job())` cancelled at the end, or the existing `until` helper pattern); do not change `Segments.kt` or other production code for it.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ControllerTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :ui:compileKotlinJvm
```

## Risks
- `play()` now runs the load on `scope` and joins it; with `backgroundScope` in `runTest` the scheduler runs it while the test waits. If an existing test hangs, check it is not joining from inside `scope`'s own job.
- A cancelled load leaves `NowPlaying(item, loading = true)` for an instant; the next load overwrites it.
- If the extension's JS call does not observe cancellation, B can still return late; `start()` must then hit a suspension point (`coroutineScope` return, `defaultQuality().first()`) before `engine.load`, which throws on a cancelled job. The test covers this.
