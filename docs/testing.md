# Testing and bug hunting

How Tyba finds bugs, and which tool to reach for. Why: [ADR 0015](adr/0015-zero-findings-gate.md). The rule: every tool runs with its full standard rule set and the tree holds zero findings, so any finding is new and fails the build.

## Before you commit
```sh
git push                                               # CI runs on every push to a pull request
gh pr checks <n> --watch                               # watch GitHub CI checks
gh run view <run> --log-failed                         # inspect failures from GitHub CI
```
All CI (builds, tests, spotless, detekt, Android lint, coverage) runs on GitHub Actions, never locally on this machine. The exception is the checks that take seconds: the pre-push hook runs `scripts/check/fast.sh` (commit and test-commit lint, `scripts/check/docs.sh`, `scripts/check/agents.sh`, and the ktlint CLI on the Kotlin files changed since `origin/dev`), and `sh scripts/check/fast.sh --fix` formats those files and regenerates `docs/adr/README.md` and the agent files. ktlint's rules live in `.editorconfig`, which Spotless reads as well, so the CLI and `spotlessCheck` agree; the script pins the ktlint jar by checksum, so a ktlint bump in `gradle/libs.versions.toml` updates the pin there too (the `checks` job runs `sh scripts/check/fast.sh --pin`, which fails until it does). The hook skips a branch delete and a tag push, and `git push --no-verify` skips it when offline. Push to a draft pull request to verify changes, inspect failures in the CI logs, and batch fixes into one push, since CI builds only the affected modules and a newer push cancels the older run. Start the reviewer as soon as the code is pushed, in parallel with CI.

CI is the only gate: it runs the full gate (`.github/workflows/ci.yml`: the commit lint, gitleaks, `scripts/check/docs.sh`, then `./gradlew --continue spotlessCheck`, `./gradlew --continue detektChecks` and `./gradlew --continue check coverageRatchet`) on every pull request, drafts included, and on every push to `dev` and `master`, with the same checks for every module ([ADR 0015](adr/0015-zero-findings-gate.md)). `static`, `tests` and `lint` run side by side ([ADR 0016](adr/0016-ci-pipeline.md)), and `configure` exercises the full `check` task graph under Isolated Projects on every run ([docs/build-performance.md](build-performance.md)). The required `check` job passes when all required jobs pass or are skipped. A change that lifts a module's coverage raises its floor in `config/coverage/floors.properties`. A branch need not be up to date with `dev` to merge (#464): merge `dev` in only on a conflict, since the push run on `dev` tests the combined tree. The `checks` job also runs `scripts/check/test-commits.sh` (a `test(...)` commit may change only tests), `scripts/dev/tests/*-test.sh` (the dev scripts, `fast.sh --fix` and the SessionStart hook, against a throwaway repository and a fake `gh`, when `scripts/dev`, `scripts/check` or `.claude/hooks` changed), `scripts/check/agents.sh` (skills, their symlinks and the Claude deny list agree with `.agents/skills` and `.antigravityignore`) and, on a pull request, `scripts/check/verification.sh` (a dependency change carries `gradle/verification-metadata.xml`, regenerated with `sh scripts/dev/verification.sh`; [docs/build-performance.md](build-performance.md#dependency-verification)). On a pull request the Gradle steps cover only the modules it touches, the modules that depend on them and `:architecture` (Konsist; `:testing` runs only when it or something it depends on changes), and are skipped for a change Gradle does not read; a change to a root build file, `gradle/`, `build-logic/` or `config/` runs every module, and so does a push to `dev` or `master` ([ADR 0016](adr/0016-ci-pipeline.md)). `build-logic` is its own build, so none of that reaches it: a change to `build-logic/`, `gradle/`, `.editorconfig` or the root `build.gradle.kts` also adds `:build-logic:convention:spotlessCheck`, `:build-logic:convention:detektChecks` and `:build-logic:convention:test` to the static and tests jobs, and a change to `config/detekt/` adds its detekt task. Its JUnit 5 tests (`build-logic/convention/src/test`) run the task types and pure functions through Gradle's `ProjectBuilder`, and `DependencyFloorsParityTest` runs the root build script's copy of the floors parser through TestKit and compares it with `parseDependencyFloors`; both are held to the same ktlint and detekt rules, with no baseline (`scripts/check/fast.sh` formats them too). `scripts/ci/affected.sh` holds the mapping and `scripts/ci/affected-test.sh` its cases ([ADR 0016](adr/0016-ci-pipeline.md)). A module build file that reads another module's files without a project dependency needs a rule there. A pull request or a push to `dev` that touches the desktop packaging (`desktopApp`, `build-logic`, `packaging`, the Gradle action and the workflows) also builds the Windows MSI and the macOS DMGs on their own runners (`.github/workflows/desktop.yml`, outside the required `check`). The nightly workflow (`.github/workflows/nightly.yml`) runs PIT and long fuzzing on `dev` every night, and by hand from the Actions page (`gh workflow run nightly.yml`). A push to `master` also submits the Gradle dependency graph for Dependabot alerts (the `dependency-submission` job, outside the gate); GitHub's automatic dependency submission is off, since it ran on every branch. The hooks run only the checks that take seconds (`scripts/check/fast.sh` before a push), so don't run the gate or a whole module's tests locally.

How a pull request reaches the required `check` job (`.github/workflows/ci.yml`):

```mermaid
flowchart TD
    push["push to a pull request, dev or master"] --> checks
    subgraph checks["checks job"]
        direction TB
        c1["commit lint, on a pull request only<br/>scripts/check/commits.sh"]
        c2["test-commit lint, on a pull request only<br/>scripts/check/test-commits.sh"]
        c3["gitleaks"]
        c4["scripts/check/docs.sh"]
        c5["scripts/check/agents.sh"]
        c6["scripts/ci/affected.sh<br/>touched modules"]
    end
    checks --> static["static<br/>spotlessCheck, detektChecks"]
    checks --> tests["tests<br/>check, coverageRatchet"]
    checks --> lint["lint<br/>Android Lint"]
    push --> configure["configure<br/>Isolated Projects dry run"]
    static --> check{{"check (required)"}}
    tests --> check
    lint --> check
    configure --> check
    checks --> check
```

On a pull request `static`, `tests` and `lint` run Gradle only for the modules `affected.sh` names and are skipped when none applies; a push to `dev` or `master` runs every module.

Two more workflows sit outside the gate. `.github/workflows/pr-agent.yml` runs PR-Agent with DeepSeek on pull request events (an automatic review and improvement suggestions, a `/review` on each push) and on `/review`, `/improve`, `/describe` and `/ask` comments, and skips cleanly when `DEEPSEEK_API_KEY` is not available, as on a fork. `.github/workflows/milestones.yml` closes a milestone once its last issue is closed.

## Layers
| Layer | Tool | Catches |
|---|---|---|
| Compiler | Kotlin, `allWarningsAsErrors` | Deprecated APIs, dead conditions |
| Formatting | ktlint through Spotless, every standard rule, whole tree | Style drift |
| Static analysis | detekt with type resolution and the Compose rules; Android Lint, warnings as errors (`config/lint/lint.xml`) | Bugs; API levels against minSdk 29, manifest and resource errors |
| Architecture | Konsist (`:architecture`) | Module layering, `sharedLogic` free of Compose, source directories without the package prefix, fakes only in `testing`, no mocking library, no function that only forwards to a public `Pref`, Koin reached only through `koinInject` or `koinViewModel` at a destination ([ADR 0002](adr/0002-module-layout-and-di.md)) |
| Unit, flows, properties | kotlin.test, Turbine, kotest-property, fakes in `testing` | Logic, emissions, edge cases |
| UI | Compose `runComposeUiTest` | Screen behaviour, headless |
| Visual | Roborazzi goldens, 1% pixel tolerance | Layout regressions across the adaptive breakpoints |
| Coverage | Kover, a floor per module that only goes up (target 85%) | Code no test runs |
| Test strength | PIT on `sharedLogic`, nightly | Code the tests run but do not check |
| Fuzzing | Jazzer: seeds in `check`, long runs nightly | Crashes on untrusted input |

detekt's `style`, `naming` and `complexity` sets and the Compose naming and API-convention rules are off, each with a `# why:` in `config/detekt/detekt.yml`: formatting belongs to ktlint and complexity is judged in review. A broad catch is either specific or a boundary (UI action runner, extension call, network or IO edge, crash handler) that never swallows `CancellationException`. The Compose rules on are those about correctness: stale lambdas in effects, boxing state, mutable parameters, `Modifier.composed`, misplaced modifiers, reused slots. The four lint rules that compare the catalog with online releases are `AndroidGradlePluginVersion`, `GradleDependency`, `NewerVersionAvailable` and `OldTargetApi`: dependency and SDK updates are changes of their own. A tool upgrade that brings findings fixes them in the same pull request, and a module's maturity never lightens its gate.

## Static checks
| Check | Run | Fix |
|---|---|---|
| Compiler warnings (errors) | any compile | Use the replacement API; `@Suppress` only where none exists, with a `why:` comment |
| ktlint | `./gradlew spotlessCheck` | `./gradlew spotlessApply`, then the rest by hand |
| detekt | `./gradlew detektChecks` (every type-resolved task `check` runs: `detektMainJvm`, `detektTestJvm`, `detektMainAndroid`, `detektMain`, `detektTest`, `detektDebug`, ...; Android app: the debug variant, no test variants) | The plain `./gradlew detekt` skips every rule that needs types, so `check` leaves it out and runs only the type-resolved tasks. Rule sets potential-bugs, exceptions, empty-blocks, coroutines and performance, plus the Compose correctness rules ([0015](adr/0015-zero-findings-gate.md)); style, naming and complexity are off. Fix the code; no baseline. A broad catch of a boundary takes `@Suppress("TooGenericExceptionCaught")` with a `why:`, and rethrows `CancellationException` first. A hard-coded dispatcher is injected as a parameter that defaults to it (`InjectDispatcher`) |
| Android Lint, warnings as errors (`check` runs it) | `./gradlew :androidApp:lint :sharedLogic:lint :sharedUI:lint :extension-api:lint` | Fix the code; no baseline. A finding inside a dependency jar that no code of ours can fix goes in `config/lint/lint.xml` with a `why:` comment ([0015](adr/0015-zero-findings-gate.md)) |
| Konsist | `:architecture:test` | Move the code where the rule says |

Lint covers `androidApp` and the Android target of `sharedLogic`, `sharedUI` and `extension-api` (`com.android.lint` from `tyba.kmp.library`). In these libraries that means `commonMain`, `jvmSharedMain` and `androidMain` as Android code. Their jvm target is not linted, and neither are the four rules that compare the catalog with the newest releases ([0015](adr/0015-zero-findings-gate.md)). `androidApp` lint ignores test sources, so it analyses the debug variant only. Its unit tests (`androidApp/src/test`) cover the app's own logic that needs no device, such as `CachedBytesTest` (JUnit 5), and the Android Room path on Robolectric, `AndroidRoomTest` (JUnit 4, below).

## Which test to write
| You are testing | Write | Where |
|---|---|---|
| Logic in `sharedLogic` | `kotlin.test` with `runTest`, fakes from `testing` | `src/commonTest` |
| A `Flow` or `StateFlow` | Turbine (`flow.test { awaitItem() }`) | `src/commonTest` |
| A parser, a codec, a round-trip | A kotest-property test over generated input | `src/commonTest` |
| A screen's behaviour | `runComposeUiTest` (v2), by text, content description or test tag | `sharedUI/src/commonTest` when platform-neutral; `sharedUI/src/jvmTest` for desktop or JVM-only fixtures |
| A screen's look | `ScreenshotTest` (Roborazzi) at compact, medium and expanded widths, light and dark | `sharedUI/src/jvmTest/kotlin/screenshots` |
| A whole user flow on desktop | A verify-tyba journey (`.agents/skills/verify-tyba`) | `.agents/skills/verify-tyba/journeys` |
| Android start-up and jank | Macrobenchmark (`./gradlew :baselineprofile:pixel6Api34BenchmarkReleaseAndroidTest`) | `baselineprofile` |
| Desktop frame time and memory of a flow | A perf journey (`journeys/perf-*.journey`, [performance](performance.md)) | `.agents/skills/verify-tyba/journeys` |
| Code that reads untrusted input | A Jazzer fuzz test | the module's `jvmTest` |

## Android host tests
The CI `tests` job runs `:sharedLogic:testAndroidHostTest` through `:sharedLogic:check` as well as `:sharedLogic:jvmTest`. Both run `sharedLogic/src/commonTest`. The Android host task proves that `commonTest` compiles and passes against the Android compilation of `sharedLogic`, but it runs on the JVM variants of Room, androidx.sqlite, bundled SQLite, QuickJS, OkHttp and the kotest engine (`sharedLogic/build.gradle.kts` substitutes them), so it does not run the Android Room runtime. The real Android artifacts cannot replace them there: Android Room has no `Room.inMemoryDatabaseBuilder` without a `Context`, which `commonTest` and `testing` call, the Android bundled driver ships only Android ABIs, and Robolectric's runner is JUnit 4 while `commonTest` binds `kotlin.test` to JUnit 5. So `sharedLogic` has no Android host tests of its own.

The Android Room path runs in `androidApp`'s unit tests on Robolectric instead (`androidApp/src/test/kotlin/library/AndroidRoomTest.kt`, run by `:androidApp:check` in the same job whenever `androidApp` or a module it depends on changed). There the classpath resolves the Android Room runtime, androidx.sqlite with its SupportSQLite API, the Android bundled driver and the Room code KSP generates for Android, and Robolectric supplies the Android framework (`Context`, `getDatabasePath`, `ConnectivityManager`, `WifiManager`). `AndroidRoomTest` opens the library through `openLibrary(context)` as the app does, writes and reads a pref, and writes a row, reopens the database file and reads it back. The Android bundled driver loads its native library from the `androidx.sqlite.driver.bundled.path` and `androidx.sqlite.driver.bundled.name` system properties when they are set, so the unit test task points them at the host natives of the same androidx.sqlite version, unpacked from `sqlite-bundled-jvm` by `:androidApp:unpackHostSqlite`; the SQLite C code and its JNI glue are the same, only the ABI differs. Robolectric tests use JUnit 4 (`org.junit.Test`, `@RunWith(RobolectricTestRunner::class)`), which the vintage engine runs on the JUnit Platform beside the Jupiter tests; `@Config(application = Application::class)` keeps `TybaApp.onCreate` out of them. Robolectric downloads its Android framework jar from Maven Central on the first run. Cost: `:androidApp:testDebugUnitTest` takes about 81 s with the download, against about 8 s without Robolectric, and it runs beside the other modules' tests, so the job's critical path does not grow by the whole difference. An instrumented test (`androidDeviceTest`) would also run the Android ABI's native library, but it needs an emulator in CI for a gain limited to that library, so the Robolectric test is the Android check of the gate. The device's own SQLite build and a migration on a device remain a manual check.

Kover counts neither host run. `sharedLogic`'s coverage floor is the JVM run of `commonTest`; the Android host task runs the same tests again, so it is disabled for Kover (`disabledForTestTasks`) and leaves the JVM coverage the ratchet measures unchanged. `androidApp` is not in the root Kover report (`build.gradle.kts`), so `AndroidRoomTest` adds no coverage either: the only `sharedLogic` code it reaches that the JVM run does not is `androidMain`'s `openLibrary`, and measuring it would put the whole Android app under the ratchet, a separate decision. Jazzer and the preference registry's module-wide reflection scan run on `:sharedLogic:jvmTest`. The reflection scan would load Android-generated Room signatures that reference `SupportSQLiteDatabase`, which the JVM SQLite API lacks.

Cost: `:sharedLogic:testAndroidHostTest` runs in parallel with `:sharedLogic:jvmTest` (about 67 s against 87 s), so the `tests` job's critical path stays near that of `jvmTest`.

`sharedUI/src/commonTest` compiles for Android but runs only on the JVM: `sharedUI` has no `androidHostTest` ([#768](https://github.com/marcosfariasdevops/tyba/issues/768) tracks it).

## Screen goldens
`./gradlew :sharedUI:verifyScreenshots` (part of `check`, [ADR 0015](adr/0015-zero-findings-gate.md)) renders Feed, Library, Browse, Subscriptions, Settings and Settings › About › What's new at 411, 840 and 1440 dp, light and dark, and compares them with `sharedUI/src/jvmTest/screenshots/golden`. A failure writes the reference, the new image and a diff to `sharedUI/build/outputs/roborazzi`. After an intended change to a screen run `./gradlew :sharedUI:recordScreenshots`, look at the changed PNGs and commit them. To cover another screen add a test to `ScreenshotTest` that calls `every("name") { ...navigate... }`. Fonts, zone, locale and clock are pinned (`screenshots/fonts.conf`, the task's JVM arguments), so a golden is the same on every machine; `UiShots` (`./gradlew :desktopApp:shots`) remains the tool for looking at every screen by eye, it compares nothing.

## Fuzz tests
`sharedLogic/src/jvmTest/kotlin/fuzz` holds one Jazzer `@FuzzTest` per reader of untrusted input: HTML (ksoup), RSS, Atom and OPML, backup files, extension archives, the NewPipe import, extension index and manifest JSON, subtitles and EPUB files. A target passes the input to the parser and tolerates only the parser's documented rejection (`rejecting(...)`); any other exception is a finding.

In the normal `:sharedLogic:jvmTest` run (CI) Jazzer only replays the seeds in `sharedLogic/src/jvmTest/resources/<package>/<Class>Inputs/<method>/`, which takes seconds. To add a regression seed, copy the `crash-<sha>` file Jazzer writes into `sharedLogic` after a finding into that directory with a descriptive name, then fix the bug. Add a seed for each new input format a target should reach.

No mocking libraries: write a fake in `testing` that behaves like the real thing.

### Flows and properties
- Turbine: `flow.test { assertEquals(a, awaitItem()); ...; ensureAllEventsConsumed() }` inside `runTest`. It waits on what the flow emits, so a test does not poll, yield in a loop or collect into a list by hand.
- kotest-property runs inside `kotlin.test` (no Kotest runner): `checkAll(props(), Arb.string()) { ... }` inside `runTest`. `props()` (`sharedLogic/src/commonTest/kotlin/Property.kt`) fixes the seed and the iteration count, so a CI failure repeats locally and the test time stays flat. Keep the count low (25 to 60) when each iteration builds a `Library`.
- Good properties: `decode(encode(x)) == x`, a parser fed any bytes or text only throws its own rejection type, and a value only the signer or the key holder could make is refused when changed. Examples: `PrefPropertyTest`, `BackupPropertyTest`, `OpmlPropertyTest`, `BridgePropertyTest`, `KeymapPropertyTest`.

## Hunting a bug
1. Reproduce it in a failing test at the lowest layer that shows it (unit, then UI, then journey).
2. Fix the code until the test passes, and keep the test.
3. Do not add a `waitUntil` for a row or pref Room loads. `testDatabase()` (`testing`) opens Room with `Dispatchers.Unconfined` as its query context, so a query, a write and the invalidation that re-runs a flow all run on the caller and `waitForIdle()` covers them; assert right after `setContent` and `waitForIdle()`. A `waitUntil` stays only for work the UI starts on its own, such as a network search, a recovery-code round trip or a clock-driven animation, and it states that cause in a `why:` comment. A new Room-backed screen test builds its library with `testLibrary()` and no wait; if it is flaky, the database was opened another way (`Room.databaseBuilder` without `setQueryCoroutineContext`) and that is the bug.
4. For a flaky test, run it in a loop (`./gradlew :<module>:jvmTest --tests <Test> --rerun`) and look for real time, unconfined dispatchers or shared state.

At runtime:
- Coroutines: run with `-Dkotlinx.coroutines.debug` and use the IntelliJ coroutine view for stuck or leaked jobs.
- Android: StrictMode and LeakCanary are on in debug builds; use the Layout Inspector (recomposition counts), the Database Inspector and the Profiler.
- Desktop: JFR and JDK Mission Control for CPU, memory and threads.

## Nightly
- Mutation testing: `./gradlew :sharedLogic:pitest` runs PIT on the jvm target and writes `sharedLogic/build/reports/pitest/index.html`. It shows code the tests run but do not check. The nightly workflow runs it by package group through `scripts/ci/nightly.sh pitest`, each group with the tests of its own packages (`-Ppitest.targetTests`), and with a threshold of killed mutants (`-Ppitest.threshold`, in the script's group table) that fails the group below it; raise a group's threshold when its score rises. The `player` group also runs `watch.WatchPlaybackTest` because it exercises the player's session controls. A group runs only when `sharedLogic` changed since it last passed (or by hand), the one tried longest ago first, and none starts once the 40-minute budget is spent; the rest wait for the next night. PIT 1.30 has no incremental analysis without the commercial arcmutate plugin, so each group starts from nothing. PIT mutates only the main classes (`--mutableCodePaths`), not Room's `*_Impl` or kotlinx.serialization's `$$serializer` classes. The scores below are each group's own tests. `rest` is informational (threshold 0) until its first score. `sync.*` and `library.*` are not run because their mutation runs do not finish within the budget (below). Narrow it with `-Ppitest.packages=subtitle.*,lock.*` (packages under `io.gitlab.marcosfariasdev.tyba.sharedlogic`). A full run on `sharedLogic` takes over 25 minutes on a shared machine, so run it by package. `HandoffTest` and `LoopbackRedirectTest` run in PIT like every other test (#339): their coverage run passes in one JVM, but their real sockets make every hanging mutant a slow TIMED_OUT, so `sync.*` takes 40 minutes or more. Run them one test class at a time with `-Ppitest.targetTests='*HandoffTest'`.
  - `player.*` (821 s): 2443 mutants, 67% killed, test strength 80%, line coverage 91%.
  - `subtitle.*,lock.*,crash.*` (98 s): 618 mutants, 69% killed, test strength 82%, line coverage 92%.
  - `trackers.*` (96 s): 737 mutants, 61% killed, test strength 78%, line coverage 85%.
  - `library.A*` to `library.E*` (own tests, main classes only): 311 mutation units, cut off after 20 minutes with 192 timed-out minions; library's coroutine and Room code makes most surviving mutants hang, and each hang costs the timeout and a new minion JVM. Splitting it further would still leave parts of over 20 minutes.
  - `sync.*` with `-Ppitest.targetTests='*HandoffTest'` (when PIT also mutated the test classes): the coverage run is green; the mutation run did not finish in 90 minutes (680+ timed-out mutants), so it has no score.
- Shrunk release builds: the `release-builds` job runs when `androidApp` or `desktopApp` (or a module they depend on) changed since it last passed. It builds the unsigned R8 Android APKs (`./gradlew :androidApp:assembleRelease`) and the ProGuard desktop jars (`./gradlew :desktopApp:proguardReleaseJars`), then a smoke test starts the shrunk desktop jars under Xvfb for 45 seconds and fails on a missing class or member (`ClassNotFoundException`, `NoClassDefFoundError`, `NoSuchMethodError` and the like) or a JVM crash. The `flatpak-arm64` job builds the arm64 Flatpak bundle on GitHub's arm64 runner under the same condition, with its own state, so the x64 job passing does not mark it; run by hand, it keeps the bundle for seven days, to try on a real aarch64 machine. The pull request gate does not run them, so a shrink break fails a night rather than a release.
- Long fuzzing runs: `./gradlew :sharedLogic:jvmTest -Pfuzz --tests '*fuzz.*'`, every night in the nightly workflow, which keeps the corpus in the Actions cache. `-Pfuzz` sets `JAZZER_FUZZ=1`, so every `@FuzzTest` mutates inputs for `FUZZ_TIME` (`sharedLogic/src/jvmTest/kotlin/fuzz/Untrusted.kt`, 30 seconds per target; Jazzer reads the budget from the annotation, so change the constant for a longer run). Each target is its own class (Jazzer runs one fuzz test per JVM), so the fuzz run forks a JVM per class; run one target with `--tests '*DecodeBackupFuzzTest'`. Jazzer keeps its corpus in the module's `.cifuzz-corpus` directory (ignored by git), so each run continues from the last.
- Coverage: `./gradlew koverHtmlReport` for the report. `./gradlew coverageRatchet` (in CI) fails when a module's line or branch coverage drops below its floor in `config/coverage/floors.properties`. Raise the floor in the change that lifts the coverage; never lower it. Generated code (Compose resources, Room's implementations) is not counted.
