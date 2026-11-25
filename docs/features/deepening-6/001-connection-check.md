---
id: 001.4
title: One connection check in core for the device page and the network check
wave: 001
depends_on: []
---

## Goal
Two Composables copy the same "check the connection" sequence over `SyncService`:
- `DeviceActions` (`ui/src/commonMain/kotlin/DevicePage.kt:242-286`): on each click (`round++`, `known = null`), clears the probes, reads `sync.knownAddresses(id)`, marks each address pending and launches `sync.probe(address)` per address inside a `LaunchedEffect(round)`; `running = round > 0 && (known == null || probes.values.any { it == null })` (`:261`).
- `NetworkCheckDialog` (`ui/src/commonMain/kotlin/NetworkCheck.kt:72-127`): the same for every group member in `LaunchedEffect(round, devices)` (`:87-94`), plus a typed-address probe with its own `typedRunning`/`typedProbe` state (`:84-86,113-121`).
Both key probes by string concatenation (`d.id + a.address`), which can collide (device `ab` + address `c…` and device `a` + address `bc…`), and `DeviceLines` (`NetworkCheck.kt:150-163`) reads that map. `DevicesSettings.kt` does not run probes (its `:343` is the pairing dialog), so it is not a third copy.

Deepen it into one **connection check** in the sync package (`core/src/commonMain/kotlin/sync/ConnectionCheck.kt`): it exposes a state (per device: its known addresses and each address's probe; the typed probe; whether a round runs) and `start(deviceIds)` / `probe(address)`. The two screens collect the state and call those; the rules (restart cancels the round before, a device with no address, the running flag) are written and tested once.

## Scope
In scope:
- New `ConnectionCheck.kt`: `ConnectionCheck`, `CheckState`, `DeviceCheck`, `TypedProbe`, `SyncService.connectionCheck(scope)`.
- `DevicePage.kt` (`DeviceActions` only) and `NetworkCheck.kt` (`NetworkCheckDialog` and `DeviceLines`) switch to it.
- New `core/src/commonTest/kotlin/sync/ConnectionCheckTest.kt`.

Behaviour to preserve (read from the current code; every item stays true):
1. Device page: nothing is checked until the user taps Check; each tap starts a new round for that one device: its addresses show "looking" (`known == null`) until `knownAddresses` answers, then every address shows pending until its probe answers. The Check button shows its spinner and is disabled while the round runs, which is until every address answered (or the device has none).
2. Device page lines: no listening port -> the "not listening" line; a device with no known address -> `devices_check_none`; else `DeviceLines(device, …, heading = false)`.
3. Network check: a round runs when the dialog opens, again when the member list changes, and on Check again; every member is checked in the round, each with its own addresses and probes.
4. A new round forgets the previous round's results, and a probe of the previous round that answers late never shows in the new one (today the `LaunchedEffect` restart cancels its children).
5. Typed probe: the Test button is enabled when the text is not blank, no typed probe runs and the port is bound; while it runs a pending line shows the trimmed address; its result line shows after; editing the text or Check again clears the result.
6. `ProbeLine`'s marks and texts, `DeviceLines`' "looking" / "no address" / per-address lines, and every test tag (`device-check`, `network-check`, `check-address`, `check-test`, `check-again`, `probe-<address>`) are unchanged.

Behaviour changes (list them in the commit body):
1. Results are keyed by device id and address separately (no concatenated key), so two devices cannot share a result.
2. In the network check, a new round shows each device as "looking" until its addresses are read again (before, it showed the previous addresses with pending marks); the device page already did this.
3. A probe that throws (not a cancellation) ends as `Probe(address, Reach.NO_ROUTE)` so the round ends; before, the exception escaped the screen's coroutine. `SyncService.probe` maps every network failure to a `Reach` itself, so this only covers the unexpected.
4. A new typed probe cancels one still running (the button is disabled meanwhile, so only a programmatic second call sees it).

Not in scope (siblings own these in wave 001; do not edit them): `SyncService.kt` (001.5 edits it; the factory is an extension function in the new file), `Pairing.kt`, `Reach.kt` (only use its types); `DevicesSettings.kt`; the rest of `DevicePage.kt` and `NetworkCheck.kt` (`DeviceFacts`, `CopyChip`, `CheckButton`, `CheckLine`, `NetworkLines`, `ProbeLine`); `GLOSSARY.md`; `STATE.md`, `ARCHITECTURE.md`, `CHANGELOG.md`.

## Files
- `core/src/commonMain/kotlin/sync/ConnectionCheck.kt`
- `core/src/commonTest/kotlin/sync/ConnectionCheckTest.kt`
- `ui/src/commonMain/kotlin/DevicePage.kt`
- `ui/src/commonMain/kotlin/NetworkCheck.kt`

## Steps
1. Work only in the worktree and branch the batch gave you (no `mstack branch`, no checkout, no other branch). Commit after each numbered step below; end each commit message with a `Refs #202` line. Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`. Comments follow the repo policy: only `// why:` comments, and KDoc on public or internal API. Read `DevicePage.kt:242-286`, `NetworkCheck.kt` whole, `sync/Reach.kt`, and `SyncService.knownAddresses` / `probe` (`SyncService.kt:415-450`).

2. `ConnectionCheck.kt` (package `io.gitlab.marcosfariasdev.tyba.core.sync`):
   ```kotlin
   /** One device in a connection check: its addresses (null until read) and each address's probe (null while it runs). */
   public data class DeviceCheck(val addresses: List<KnownAddress>? = null, val probes: Map<String, Probe?> = emptyMap()) {
       /** Every address answered, or the device has none. */
       val done: Boolean get() = addresses != null && addresses.all { probes[it.address] != null }
   }

   /** A probe of an address the user typed; [result] null while it runs. */
   public data class TypedProbe(val address: String, val result: Probe? = null)

   public data class CheckState(
       /** Whether any round was started. */
       val started: Boolean = false,
       val devices: Map<String, DeviceCheck> = emptyMap(),
       val typed: TypedProbe? = null,
   ) {
       /** A round runs: some device of it has not answered. */
       val running: Boolean get() = devices.values.any { !it.done }
   }

   /** Settings' connection check (ADR 0030): what answers at each known address of the group's devices, and at an address the user types. */
   public class ConnectionCheck internal constructor(
       private val scope: CoroutineScope,
       private val known: suspend (deviceId: String) -> List<KnownAddress>,
       private val probe: suspend (address: String) -> Probe,
   ) {
       public val state: StateFlow<CheckState>
       /** Starts a round over [deviceIds]: the round before is cancelled and forgotten. */
       public fun start(deviceIds: List<String>)
       /** Probes [address] (trimmed); one running before is cancelled. */
       public fun probe(address: String)
       public fun clearTyped()
   }

   /** A connection check over this service, its probes running in [scope] (the screen's). */
   public fun SyncService.connectionCheck(scope: CoroutineScope): ConnectionCheck = ConnectionCheck(scope, { knownAddresses(it) }, { probe(it) })
   ```
   Rules: one `MutableStateFlow<CheckState>`; `start` cancels the previous round's `Job`, sets `started = true` and every device to `DeviceCheck()` in one update, then launches one round job (a child `Job` of `scope`'s) where each device reads its addresses (sequentially per device, as the network check did; launch each device in its own child so a slow `known` does not hold the others), sets them with every probe null, and launches one probe per address; every result is written with `state.update` into `devices[deviceId].probes[address]` only if that round's job is still the current one (`// why:` a late answer of a cancelled round must not show in the new one). A throwing `known` gives that device an empty address list; a throwing probe writes `Probe(address, Reach.NO_ROUTE)`; `CancellationException` is always rethrown. `probe(address)` sets `typed = TypedProbe(address.trim())` and launches the probe (cancelling the previous typed job), writing the result only if the typed address is unchanged. Commit.

3. `ConnectionCheckTest.kt` (package `io.gitlab.marcosfariasdev.tyba.core.sync`). Fakes: `known` from a map `deviceId -> List<KnownAddress>`; `probe` waiting on a `CompletableDeferred<Probe>` per address (a map you complete from the test) and counting calls. `runBlocking`, a `CoroutineScope(Dispatchers.Default + SupervisorJob())` cancelled at the end, waits with `withTimeout(5_000) { check.state.first { … } }`. Cases:
   - `beforeAnyRoundNothingRuns`: `state.value == CheckState()`, `running == false`.
   - `aRoundRunsUntilEveryAddressAnswered`: device `d` with addresses `a1`, `a2`: after `start(listOf("d"))` `running` is true and both probes are null; complete `a1` -> still running; complete `a2` -> `running` false and both results in `devices["d"]!!.probes`.
   - `aDeviceWithoutAddressesEndsAtOnce`: `known` returns empty: `devices["d"]!!.addresses == emptyList()`, `running == false`.
   - `restartMidRunForgetsTheRoundBefore`: start, leave `a1` pending, start again: `a1`'s probe of round one is cancelled (its `CompletableDeferred` waiter is cancelled, or completing it later changes nothing) and `devices["d"]!!.probes["a1"]` is null until round two's probe answers.
   - `aSlowProbeHoldsOnlyItsOwnLine`: two devices; `d1`'s probe answers, `d2`'s waits: `devices["d1"]!!.done` and `running` true.
   - `aFailingProbeEndsTheRound`: the probe throws `IllegalStateException`: that address's result is `Reach.NO_ROUTE`, `running` false.
   - `resultsAreKeptPerDeviceAndAddress`: device `ab` with address `c:1` and device `a` with address `bc:1` both get their own result (the old concatenated key would collide).
   - `aTypedProbeRunsAndClears`: `probe(" 1.2.3.4:5 ")`: `typed == TypedProbe("1.2.3.4:5")`; complete it: `typed.result` set; `clearTyped()` -> `typed == null`; a new `probe` while one waits cancels the first (its late answer does not land).
   Run `flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*ConnectionCheckTest*'`; commit.

4. UI.
   - `NetworkCheck.kt`: `DeviceLines(device: SyncDevice, check: DeviceCheck?, heading: Boolean = true)`: `check?.addresses == null` -> the "looking" line; empty -> "no address"; else each address with `check.probes[a.address]`. In `NetworkCheckDialog`: `val check = remember(sync) { sync.connectionCheck(scope) }`, `val st by check.state.collectAsState()`; `LaunchedEffect(round, devices) { check.start(devices.map { it.id }) }`; `devices.forEach { d -> DeviceLines(d, st.devices[d.id]) }`; the typed field: `onValueChange = { typed = it; check.clearTyped() }`, Test enabled when `typed.isNotBlank() && port != null && (st.typed == null || st.typed!!.result != null)` (today's rule: not blank, no typed probe running, port bound), onClick `check.probe(typed)`; pending line while `st.typed != null && st.typed.result == null` showing `st.typed.address`; result line `st.typed?.result?.let { ProbeLine(it, expected = null) }`; Check again: `round++; check.clearTyped()`. Delete `known`, `probes`, `typedProbe`, `typedRunning`.
   - `DevicePage.kt` `DeviceActions`: `val check = remember(sync) { sync.connectionCheck(scope) }`, `val st by check.state.collectAsState()`; Check button `CheckButton(st.running, …) { check.start(listOf(p.device.id)) }`; lines shown when `st.started`; `val dc = st.devices[p.device.id]`; `dc?.addresses?.isEmpty() == true` -> `devices_check_none`; else `DeviceLines(p.device, dc, heading = false)`. Delete `round`, `known`, `probes` and the `LaunchedEffect(round)`.
   - Remove imports nothing uses (`mutableStateMapOf`, `Probe`, `KnownAddress` where unused, `launch`).
   Run `flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm` and the UI tests of the acceptance; commit.

5. Run every acceptance command; fix; commit.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :core:jvmTest --tests '*ConnectionCheckTest*' --tests '*AddressesTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:jvmTest --tests '*DevicesCheckTest*' --tests '*DevicePageTest*'
flock /tmp/tyba-gradle.lock ./gradlew :ui:compileKotlinJvm :desktopApp:compileKotlin
env ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}" flock /tmp/tyba-gradle.lock ./gradlew :androidApp:compileDebugKotlin
! grep -nE '\.id \+ a\.address|sync\.probe\(|mutableStateMapOf<String, Probe\?>' ui/src/commonMain/kotlin/DevicePage.kt ui/src/commonMain/kotlin/NetworkCheck.kt
grep -q 'fun SyncService.connectionCheck(' core/src/commonMain/kotlin/sync/ConnectionCheck.kt
```

## Risks
- `DevicePage.kt:140` (`DeviceFacts`) still calls `sync.knownAddresses` for the address chips; that is a read, not a check, and stays.
- The check's jobs live in the screen's `rememberCoroutineScope`; leaving the page or closing the dialog cancels them, as the `LaunchedEffect`s did.
- `DevicesCheckTest.pairingShowsAQrCodeAndTheCheckTestsAnAddress` probes the real service on loopback; it exercises the typed probe end to end and must pass unchanged.
