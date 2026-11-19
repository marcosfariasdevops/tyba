---
id: 001.2
title: Engine contract, shared FakeEngine and the :testing module
wave: 001
depends_on: []
---

## Goal
Every `PlayerEngine` behaves the same on three points, checked by one abstract test suite: mute (and volume) carry over to the next source, `EngineEvent.Ended` fires once per source, and `EngineState.started` stays false until playback really begins. Setting the volume unmutes inside the engine, so the UI stops calling `setMuted(false)` before `setVolume`. One `FakeEngine` and one `testLibrary()` live in a new test-only module `:testing`.

## Scope
In scope:
- New KMP module `:testing` (JVM target only) with `FakeEngine`, `EngineContract`, `testLibrary()`, `testDatabase()`. Only test source sets depend on it: core `commonTest`, ui `jvmTest`, desktop `jvmTest`.
- Remove the three `FakeEngine` copies (core commonTest, ui `TestHost.kt`, desktop `UiShots.kt`) and the two `testLibrary()` bodies (core `TestLibrary.kt`, ui `TestHost.kt`).
- Split the test doubles that wave 2 edits out of `TestHost.kt` and `UiShots.kt` into their own files (pure moves, see step 6), so wave 2 siblings do not collide.
- mpv: a small `MpvPort` seam so the contract runs on the real `MpvEngine` logic against a fake libmpv; mpv `setVolume` unmutes; state reflects mute/volume at once.
- Media3: stop resetting mute in `load`; `setVolume` unmutes.
- UI: drop `engine.setMuted(false)` before `setVolume` (`PlayerScreen.kt` ~272 and ~571, `MusicPlayer.kt` ~223).

Not in scope: running the contract on Media3 (needs Robolectric or a device; only compiled here), any other engine change, `PlayerPlatform` (002.3), `DownloadHost` (002.2).

Call sites stay as they are: `testLibrary()` and `FakeEngine` keep their package and names, so the ~50 test files that call them need no edits (sibling 001.1 edits some of them in parallel).

## Files
- `settings.gradle.kts`
- `testing/build.gradle.kts`
- `testing/src/commonMain/kotlin/FakeEngine.kt`
- `testing/src/commonMain/kotlin/EngineContract.kt`
- `testing/src/commonMain/kotlin/TestLibrary.kt`
- `core/build.gradle.kts`
- `ui/build.gradle.kts`
- `desktop/build.gradle.kts`
- `core/src/commonMain/kotlin/player/Engine.kt`
- `core/src/commonTest/kotlin/player/FakeEngine.kt` (delete)
- `core/src/commonTest/kotlin/library/TestLibrary.kt` (delete)
- `core/src/commonTest/kotlin/player/FakeEngineContractTest.kt`
- `core/src/commonTest/kotlin/player/ControllerTest.kt` (only if the shared fake needs it)
- `ui/src/jvmTest/kotlin/TestHost.kt`
- `ui/src/jvmTest/kotlin/FakeHost.kt`
- `ui/src/jvmTest/kotlin/VideoSurfaceIdentityTest.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/kotlin/player/MusicPlayer.kt`
- `desktop/src/jvmMain/kotlin/player/MpvEngine.kt`
- `desktop/src/jvmMain/kotlin/player/MpvPort.kt`
- `desktop/src/jvmTest/kotlin/player/MpvEngineContractTest.kt`
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt`
- `desktop/src/jvmTest/kotlin/shots/ShotsPlatform.kt`
- `desktop/src/jvmTest/kotlin/shots/ShotsHost.kt`
- `android/src/main/kotlin/player/Media3Engine.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. Module `:testing`. Add `":testing"` to the `include(...)` in `settings.gradle.kts`. `testing/build.gradle.kts`:
   ```kotlin
   plugins { alias(libs.plugins.kotlin.multiplatform) }
   kotlin {
       jvmToolchain(21)
       jvm()
       sourceSets {
           commonMain.dependencies {
               api(project(":core"))
               api(libs.kotlin.test)
               api(libs.coroutines.test)
               implementation(libs.ktor.client.mock)
               implementation(libs.room.runtime)
               implementation(libs.sqlite.bundled)
           }
           // why: kotlin.test's @Test needs its JUnit actual in a main source set too
           jvmMain.dependencies { api(kotlin("test-junit")) }
       }
   }
   ```
   Wire it into test source sets only: core `commonTest.dependencies { implementation(project(":testing")) }`, ui `jvmTest.dependencies { implementation(project(":testing")) }`, desktop `jvmTest.dependencies { implementation(project(":testing")) }`. Never in a main source set or in `:android`.
3. `testing/src/commonMain/kotlin/TestLibrary.kt`, package `io.gitlab.marcosfariasdev.tyba.core.library` (same package as before, so call sites resolve unchanged). Move the body of core's `TestLibrary.kt` and make it public with two more parameters:
   ```kotlin
   public fun testDatabase(): TybaDatabase = Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build()
   public fun testLibrary(
       http: HttpClient = HttpClient(MockEngine { respond("", HttpStatusCode.NotFound) }) { expectSuccess = true },
       extensionHttp: HttpFetcher = HttpFetcher { HttpResponse(it.url, 404, emptyMap(), "") },
       now: Long = 1_000_000L,
       db: TybaDatabase = testDatabase(),
       clock: () -> Long = { now },
   ): Library = Library(db, http, extensionHttp, CoroutineScope(Dispatchers.Unconfined), clock)
   ```
   Delete `core/src/commonTest/kotlin/library/TestLibrary.kt`. In `ui/src/jvmTest/kotlin/TestHost.kt` replace the ui `testLibrary()` body with a wrapper (wave 2 calls it with a db):
   `internal fun testLibrary(db: TybaDatabase = testDatabase()): Library = io.gitlab.marcosfariasdev.tyba.core.library.testLibrary(db = db, clock = { System.currentTimeMillis() })`.
4. `testing/src/commonMain/kotlin/FakeEngine.kt`, package `io.gitlab.marcosfariasdev.tyba.core.player`, public. Start from core's `FakeEngine` (keep `state: MutableStateFlow`, `events: MutableSharedFlow(extraBufferCapacity = 16)`, `loaded`, `seeks`, `cap`, `navigation`) and change it to follow the contract:
   ```kotlin
   public class FakeEngine(
       /** true: a load starts at once (what the controller tests want); false: [begin] starts it. */
       private val autoStart: Boolean = true,
       /** Replaces the state a load produces (UiShots shows a fixed position, tracks and heights). */
       private val loadedState: ((MediaSource) -> EngineState)? = null,
   ) : PlayerEngine
   ```
   `load`: `state.value = (loadedState?.invoke(source) ?: EngineState(loaded = true, positionMillis = source.startMillis, live = source.live)).copy(started = autoStart, volume = old.volume, muted = old.muted)` and re-arm Ended. `setVolume(v)` sets `volume = v, muted = false`. `begin()` sets `started = true, playing = true`. `finish()` sets `ended = true, playing = false` and emits `EngineEvent.Ended` only the first time per load. `stop()` resets to `EngineState(volume = old.volume, muted = old.muted)`.
   Delete `core/src/commonTest/kotlin/player/FakeEngine.kt` and the `FakeEngine` class in `TestHost.kt`; `VideoSurfaceIdentityTest.kt` imports `io.gitlab.marcosfariasdev.tyba.core.player.FakeEngine`. If `ControllerTest` breaks on the new mute/volume carry-over, fix the test expectations, not the fake.
5. `testing/src/commonMain/kotlin/EngineContract.kt`, package `io.gitlab.marcosfariasdev.tyba.core.player`:
   ```kotlin
   public abstract class EngineContract {
       /** A fresh engine for one test. */
       protected abstract fun engine(): PlayerEngine
       /** Makes the loaded source start drawing frames and lets the engine publish its state. */
       protected abstract suspend fun startPlayback(e: PlayerEngine)
       /** Makes the loaded on-demand source reach its end and lets the engine publish its state. */
       protected abstract suspend fun reachEnd(e: PlayerEngine)
       protected open fun source(n: Int): MediaSource = MediaSource(url = "file:///contract/$n.mp4", kind = StreamKind.PROGRESSIVE, title = "contract $n")

       @Test fun muteCarriesOverToTheNextSource()   // load(1); setMuted(true); load(2) -> muted; startPlayback -> still muted
       @Test fun volumeCarriesOverToTheNextSource() // setVolume(0.3f); load(1); load(2) -> volume 0.3 after startPlayback
       @Test fun settingTheVolumeUnmutes()          // load(1); setMuted(true); setVolume(0.5f) -> muted false, volume 0.5 (read state right after the calls)
       @Test fun startedOnlyOncePlaybackBegins()    // load(1) -> started false; startPlayback -> true; load(2) -> false
       @Test fun endedFiresOncePerSource()          // collect events; load(1); startPlayback; reachEnd twice -> one Ended; load(2); startPlayback; reachEnd -> two in total
   }
   ```
   Each test is `= runTest { ... }`; collect events with `backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { e.events.collect { got += it } }` before loading; release the engine at the end.
6. Split the wave-2 test doubles out (moves, no behaviour change):
   - `ui/src/jvmTest/kotlin/FakeHost.kt`: the `FakeHost : DownloadHost` class moved verbatim from `TestHost.kt` (`internal`). `TestHost.kt` keeps `FakePlatform`, `testPlayerUi`, `testShell`, `TestHost`.
   - `desktop/src/jvmTest/kotlin/shots/ShotsPlatform.kt`: `UiShots`' private `FakePlatform`, as top-level `internal class ShotsPlatform : PlayerPlatform` using `FakeEngine(loadedState = { EngineState(loaded = true, positionMillis = shotPosition, durationMillis = 1_822_000, ...same fields as today...) })` and a top-level `internal var shotPosition = 754_000L` (replaces `FakeEngine.position`; line ~372 sets `shotPosition = it`).
   - `desktop/src/jvmTest/kotlin/shots/ShotsHost.kt`: `UiShots`' private `FakeHost` object as top-level `internal object ShotsHost : DownloadHost`.
   - `UiShots.kt`: delete its `FakeEngine`, `FakePlatform`, `FakeHost`; `env()` uses `ShotsPlatform()` and `ShotsHost`.
7. mpv. New `desktop/src/jvmMain/kotlin/player/MpvPort.kt`:
   ```kotlin
   /** What MpvEngine needs from libmpv; tests replace it. */
   internal interface MpvPort {
       fun get(name: String): String?
       fun set(name: String, value: String)
       fun command(c: String)
       fun load(path: String)
       fun stop()
       fun close()
   }
   /** The real one: owns Mpv, LocalMpvPlayer and the renderer; initializes lazily on first use (keep the existing why-comments). */
   internal class LibMpvPort(scope: CoroutineScope) : MpvPort { val renderer: MpvRenderer ... }
   ```
   Move `forceCNumericLocale`, the `Mpv(MpvConfig(...))` creation, `LocalMpvPlayer`, `ready` and `MpvRenderer` creation into `LibMpvPort`. `MpvEngine` becomes `class MpvEngine internal constructor(scope: CoroutineScope, private val port: MpvPort, autoPoll: Boolean)` with `constructor(scope: CoroutineScope) : this(scope, LibMpvPort(scope), true)`; `internal val renderer get() = (port as LibMpvPort).renderer` (DesktopPlayerPlatform keeps compiling unchanged); the 250 ms poll loop starts only when `autoPoll`; `poll()` becomes `internal`. Drop the unused `val player: LocalMpvPlayer`. Behaviour changes: `setVolume(v)` also sets `mute` to `no`; `load`, `setMuted` and `setVolume` publish `muted`/`volume` into `_state` at once (under `stateLock`), the load state reading them from the port (`mute` = "yes", `volume`/100). `screenshot(file)` keeps working through `port.command`.
8. `desktop/src/jvmTest/kotlin/player/MpvEngineContractTest.kt`: `class MpvEngineContractTest : EngineContract()` with a `FakeMpv : MpvPort` (a property map; `load(path)` sets `path`, clears `time-pos`, sets `core-idle=yes`, `eof-reached=no`; `set` stores; `mute`/`volume` persist across loads like real mpv). `engine()` = `MpvEngine(CoroutineScope(Dispatchers.Unconfined), FakeMpv(), autoPoll = false)`; `startPlayback` sets `time-pos=1.0`, `core-idle=no`, `pause=no`, then `poll()`; `reachEnd` sets `eof-reached=yes`, then `poll()`.
9. `core/src/commonTest/kotlin/player/FakeEngineContractTest.kt`: `class FakeEngineContractTest : EngineContract()` with `FakeEngine(autoStart = false)`, `startPlayback = begin()`, `reachEnd = finish()`.
10. Media3 (`Media3Engine.kt`): remove `muted = false` from `load`; `setVolume` sets `muted = false` and applies `exo.volume = volume`. Document the rules on `PlayerEngine` in `Engine.kt`: `setVolume` unmutes; mute and volume carry over to the next `load`; `Ended` once per source; `started` false until frames advance.
11. UI: `PlayerScreen.kt` drag-volume handler and volume slider, `MusicPlayer.kt` slider: call only `engine.setVolume(v)`.
12. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*FakeEngineContractTest*'
./gradlew :desktop:jvmTest --tests '*MpvEngineContractTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
test -f testing/build.gradle.kts
test ! -e core/src/commonTest/kotlin/player/FakeEngine.kt
test ! -e core/src/commonTest/kotlin/library/TestLibrary.kt
test -f ui/src/jvmTest/kotlin/FakeHost.kt
test -f desktop/src/jvmTest/kotlin/shots/ShotsPlatform.kt
test -f desktop/src/jvmTest/kotlin/shots/ShotsHost.kt
! grep -rn 'class FakeEngine' core/src ui/src desktop/src
! grep -rn 'setMuted(false)' ui/src/commonMain
! ./gradlew -q :desktop:dependencies --configuration jvmRuntimeClasspath | grep -q "project ':testing'"
! ./gradlew -q :android:dependencies --configuration releaseRuntimeClasspath | grep -q "project ':testing'"
```

## Risks
- `:testing` depends on `:core` and core's tests depend on `:testing`: no task cycle (core test compile needs core main only), but core's main classes appear twice on its test classpath. If Gradle or Kotlin complains, use `implementation(project(":testing")) { exclude(group = "tyba", module = "core") }` or the group Gradle reports.
- `testLibrary()` in ui tests now uses a 404 mock HTTP client instead of a real one; a ui test that silently relied on the network would show up here. Pass a client through the wrapper only if a test needs one.
- The shared `FakeEngine` reports `loaded/started` after `load` where the old ui fake did nothing; a ui test that expected an unloaded player may need its expectation updated.
- Media3 is only compiled, not run against the contract. Keep its change to the two lines above.
- `kotlin("test-junit")` assumes the JUnit 4 runner the other modules use (kotlin-test-junit is in the Gradle cache); if the build uses JUnit 5 instead, use `test-junit5`.
