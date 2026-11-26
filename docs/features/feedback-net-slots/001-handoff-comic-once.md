---
id: 001.2
title: A handed-off comic reaches the reader once (HandoffTest race)
wave: 001
depends_on: []
---

## Goal
Issue #200. `HandoffTest.aHandedOffComicGoesToTheOpenerNotTheEngine` fails now and then. The double delivery is a real bug in `Handoff.kt`. A comic goes to the opener (`UnplayableSink`), so `controller.nowPlaying` stays null. The next `combine(nowPlaying, engine.state)` emission then runs `onLocal(np = null, ...)`, which clears `prepared` because `np?.item?.key() != p.key`. The next candidates emission (the peer's remote update, or the stored `HandoffPref`) calls `takeUp` again, which prepares the comic a second time. Fix the code, then make the test wait for the settled state.

## Scope
In: `Handoff.kt` (`Prepared`, `onLocal`, `takeUp`) and `HandoffTest.kt`.
Not in: `PlayerController`, device sync, video handoff behaviour (unchanged).

## Files
- `core/src/commonMain/kotlin/sync/Handoff.kt`
- `core/src/commonTest/kotlin/sync/HandoffTest.kt`

## Steps
Work only in the worktree and branch the batch gave you. Commit after each step. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...` (export `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk}` if there is no `local.properties`). Comments: only `// why:`, plus KDoc on public or internal API.

1. Red test. In `HandoffTest.kt` add `aHandedOffComicIsHandedOnceWhenStateChangesAfterwards`:
   - Use `pairedPair()` and the same comic `PlayItem` as `aHandedOffComicGoesToTheOpenerNotTheEngine`. Write `RemotePlayback("other", "Tablet", comic.toWire(), 3, false, now + 1_000)` with `b.library.set(HandoffPref, ...)`.
   - `soon { b.handed.firstOrNull() }`.
   - `b.engine.setVolume(0.5f)`. This makes `onLocal` run with `np == null`.
   - `delay(200)`, then write `HandoffPref` again: the same item with `atMillis + 1_000`. This makes a candidates emission.
   - `delay(500)`, then `assertEquals(listOf("ch1"), b.handed.toList())` and `assertEquals(1, b.events.count { it is HandoffEvent.Prepared })`.
   - Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*HandoffTest*'` and confirm the new test fails. Commit.
2. Fix `Handoff.kt`:
   - `private data class Prepared(val key: String, val from: RemotePlayback, val handedOver: Boolean)`. In `takeUp`, set `handedOver = Opening.of(newest.item.toPlayItem()) != Opening.Play` (import `io.gitlab.marcosfariasdev.tyba.core.library.Opening`; it is the rule `PlayerController` uses at `Controller.kt:175`).
   - In `onLocal`, replace the first clear with: `if (p != null && np?.item?.key() != p.key && !(p.handedOver && np == null)) prepared = null`. Add `// why: a comic goes to the reader and never becomes nowPlaying, so an empty player does not mean the user left it`.
   - `takeUp` needs no other change: with `np == null` and the same key it only refreshes `from`. A different key from a peer still prepares the new item.
   - Run the tests; the new one passes. Commit.
3. Harden the flaky test `aHandedOffComicGoesToTheOpenerNotTheEngine`. After `soon { b.handed.firstOrNull() }`, wait for `soon { b.events.firstOrNull() }` (Prepared Tablet), then `delay(300)` (as `aDeviceThatPlaysKeepsItsOwnItem` does), then assert `listOf("ch1")`, `nowPlaying == null` and exactly one `Prepared` event. Commit.
4. Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*HandoffTest*' --rerun` three times; all pass. Then run the acceptance commands. The last commit message ends with `Closes #200`.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*HandoffTest*'
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.sync.*' --tests '*ControllerTest*' --tests '*OpeningTest*'
```

## Risks
- Videos and podcasts keep `handedOver = false`, so closing a prepared video still clears `prepared` as before.
- The tests run real TLS pairing on loopback. Keep the existing `soon` timeout of 30 s, and don't add fixed sleeps longer than 500 ms.
