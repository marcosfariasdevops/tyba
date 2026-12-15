# Testing and bug hunting

How Tyba finds bugs, and which tool to reach for. Why: [ADR 0015](adr/0015-zero-findings-gate.md). The rule: every tool runs with its full standard rule set and the tree holds zero findings, so any finding is new and fails the build.

## Before you commit
```sh
git push                                               # CI runs on every push to a pull request
gh pr checks <n> --watch                               # watch GitHub CI checks
gh run view <run> --log-failed                         # inspect failures from GitHub CI
```
All CI (builds, tests, spotless, detekt, Android lint, coverage) runs on GitHub Actions, never locally on this machine. The exceptions catch what would otherwise cost a CI run: the pre-push hook runs `scripts/check/fast.sh` (commit and test-commit lint, `scripts/check/docs.sh`, `scripts/check/agents.sh`, the ktlint CLI on the Kotlin files changed since `origin/dev`, and the shell tests of `scripts/dev/tests` and `scripts/ci` when a path they read changed) and then `scripts/check/compile.sh` (the light gate's compile tasks for the affected modules through `tyba-gradle`, about a minute; `TYBA_PUSH_COMPILE=0` skips it); one module's tests filtered with `--tests` may run through `tyba-gradle` (`tyba-gradle :sharedLogic:jvmTest --tests '*FooTest'`); and `sh scripts/check/compile.sh --detekt` runs the affected modules' detekt on request. `sh scripts/check/fast.sh --fix` formats the changed Kotlin files and regenerates `docs/adr/README.md` and the agent files. ktlint's rules live in `.editorconfig`, which Spotless reads as well, so the CLI and `spotlessCheck` agree; the script pins the ktlint jar by checksum, so a ktlint bump in `gradle/libs.versions.toml` updates the pin there too (the `checks` job runs `sh scripts/check/fast.sh --pin`, which fails until it does). The hook skips a branch delete and a tag push, and `git push --no-verify` skips it when offline. Push to a draft pull request to verify changes, inspect failures in the CI logs, and batch fixes into one push, since CI builds only the affected modules and a newer push cancels the older run. Start the reviewer as soon as the code is pushed, in parallel with CI, at the tier `scripts/dev/review-tier.sh` names (below).

CI is the only gate: it runs the full gate (`.github/workflows/ci.yml`: the commit lint, gitleaks, `scripts/check/docs.sh`, then `./gradlew --continue spotlessCheck`, `./gradlew --continue detektChecks` and `./gradlew --continue check coverageRatchet`) on every pull request, drafts included, and on every push to `dev` and `master`, with the same checks for every module ([ADR 0015](adr/0015-zero-findings-gate.md)). `static`, `tests` and `lint` run side by side ([ADR 0016](adr/0016-ci-pipeline.md)), and `configure` exercises the full `check` task graph under Isolated Projects on pushes and on pull requests that select Gradle tasks ([docs/build-performance.md](build-performance.md)). The required `check` job passes when all required jobs pass or are skipped. A change that lifts a module's coverage raises its floor in `config/coverage/floors.properties`. A branch need not be up to date with `dev` to merge (#464): merge `dev` in only on a conflict, since the push run on `dev` tests the combined tree. The `checks` job also runs `scripts/check/test-commits.sh` (a `test(...)` commit may change only tests), `scripts/dev/tests/*-test.sh` (the dev scripts, `fast.sh --fix` and the SessionStart hook, against a throwaway repository and a fake `gh`, when `scripts/dev`, `scripts/check` or `.claude/hooks` changed) and `scripts/check/agents.sh` (skills, their symlinks and the Claude deny list agree with `.agents/skills` and `.antigravityignore`, `CLAUDE.md` imports `AGENTS.md`, and the Codex agents and the Antigravity subagents and rules are generated from `.agents/roles` and the nested `AGENTS.md` files). On a pull request the Gradle steps cover only the modules it touches, the modules that depend on them and `:architecture` (Konsist; `:testing` runs only when it or something it depends on changes), and are skipped for a change Gradle does not read; a change to a root build file, `gradle/`, `build-logic/` or `config/` runs every module, and so does a push to `dev` or `master` ([ADR 0016](adr/0016-ci-pipeline.md)). `build-logic` is its own build, so none of that reaches it: a change to `build-logic/`, `gradle/`, `.editorconfig` or the root `build.gradle.kts` also adds `:build-logic:convention:spotlessCheck`, `:build-logic:convention:detektChecks` and `:build-logic:convention:test` to the static and tests jobs, and a change to `config/detekt/` adds its detekt task. Its JUnit 5 tests (`build-logic/convention/src/test`) run the task types and pure functions through Gradle's `ProjectBuilder`, and `DependencyFloorsParityTest` runs the root build script's copy of the floors parser through TestKit and compares it with `parseDependencyFloors`; both are held to the same ktlint and detekt rules, with no baseline (`scripts/check/fast.sh` formats them too). `scripts/ci/affected.sh` holds the mapping and `scripts/ci/affected-test.sh` its cases ([ADR 0016](adr/0016-ci-pipeline.md)). A module build file that reads another module's files without a project dependency needs a rule there. A pull request or a push to `dev` that touches the desktop packaging (`desktopApp`, `build-logic`, `packaging`, the Gradle action and the workflows) also builds the Windows MSI and the macOS DMGs on their own runners (`.github/workflows/desktop.yml`, outside the required `check`). The nightly workflow (`.github/workflows/nightly.yml`) runs PIT and long fuzzing on `dev` every night, and by hand from the Actions page (`gh workflow run nightly.yml`). A push to `master` also submits the Gradle dependency graph for Dependabot alerts (the `dependency-submission` job, outside the gate); GitHub's automatic dependency submission is off, since it ran on every branch. The hooks run the checks that take seconds and the compile (`scripts/check/fast.sh`, then `scripts/check/compile.sh`, before a push), so don't run the gate or a whole module's tests locally.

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
    checks --> compile["compile, into milestone/* only<br/>spotlessCheck, compile tasks"]
    checks -->|"Gradle tasks selected"| configure["configure<br/>Isolated Projects dry run"]
    static --> check{{"check (required)"}}
    tests --> check
    lint --> check
    compile --> check
    configure --> check
    checks --> check
```

On a pull request `static`, `tests` and `lint` run Gradle only for the modules `affected.sh` names and are skipped when none applies; a push to `dev` or `master` runs every module.

A pull request whose base is a milestone's integration branch (`milestone/*`, [ADR 0024](adr/0024-milestone-integration-branches.md)) runs the light gate: `static`, `tests` and `lint` are skipped, and the `compile` job runs the `spotless` tasks and the `compile` line of `affected.sh`, the main and test Kotlin compilations of the affected modules for the JVM and Android (`compileKotlinJvm`, `compileTestKotlinJvm`, `compileAndroidMain` and `compileAndroidHostTest` in a KMP module, `compileKotlin` and `compileTestKotlin` in a JVM one, `compileDebugKotlin` and `compileDebugUnitTestKotlin` in `androidApp`). `checks` and `configure` run as usual, and `desktop.yml` does not run. No push runs `compile`, so it restores the `tests` job's Gradle home and build cache when it has none of its own (the `fallback-job` input of `.github/actions/gradle`). The milestone's pull request into `dev` runs the full gate. Before pushing to a branch into a milestone, compile locally with the same tasks through `tyba-gradle`.

The model review is not part of the gate either, and how deep it goes follows from the paths a pull request touches: `scripts/dev/review-tier.sh` (tested by `scripts/dev/tests/review-tier-test.sh`) prints `skip`, `light`, `standard` or `deep`, `pr.sh` prints it after each push and labels the pull request `review:<tier>`, and `finish.sh` recomputes it on the head with the base branch's copy of the script (so a pull request that changes it never decides its own review, and a base without it counts as `standard`) before it queues auto-merge, which a `skip` head gets without a review and any other head once a reviewer of its tier or above approved it (the verdict line names the tier; one without a tier counts as `standard`). The tiers' agents come from the `variant:` lines of `.agents/roles/reviewer.md`, with model and effort set from the Artificial Analysis Intelligence Index (the second table):

| Tier | Agent | Claude Code | Codex effort | Antigravity | Why |
|---|---|---|---|---|---|
| `skip` | none | | | | docs, strings whose placeholders stay the same, and metainfo or desktop file lines that are only release notes or translations: nothing that runs can break |
| `light` | `reviewer-light` | Sonnet 5.5, low | low | flash | index 26 in 2.5 min; Haiku 5.5 at medium scores 25 with more tokens and time |
| `standard` | `reviewer` | Sonnet 5.5, high | medium | main model | index 41 at $1.64 a task, a third less than Opus 5.5 at medium (48, $2.45); CI catches what breaks code, and what needs depth is `deep` |
| `deep` | `reviewer-deep` | Opus 5.5, xhigh | high | main model | index 58; high to xhigh gains 6 points, max only 1 more |

The current Claude models on the [Artificial Analysis Intelligence Index](https://artificialanalysis.ai/providers/anthropic), read on 2026-12-15. Cost, output tokens and minutes are per Index task; the price is per million tokens at every effort, from the [Claude pricing page](https://platform.claude.com/docs/en/about-claude/pricing):

| Model | Price in / out per MTok | Effort | Index | Cost per task | Output tokens per task | Minutes per task |
|---|---|---|---|---|---|---|
| Fable 5.2 | $8 / $40 | max | 65 | $26.54 | 274k | 42.5 |
| Fable 5.2 | $8 / $40 | xhigh | 62 | $14.83 | 162k | 25.2 |
| Fable 5.2 | $8 / $40 | high | 62 | $9.08 | 97.8k | 15.4 |
| Fable 5.2 | $8 / $40 | medium | 56 | $3.80 | 43.1k | 6.7 |
| Fable 5.2 | $8 / $40 | low | 54 | $3.10 | 35.9k | 5.5 |
| Opus 5.5 | $4 / $20 | max | 59 | $10.04 | 173k | 25.7 |
| Opus 5.5 | $4 / $20 | xhigh | 58 | $6.05 | 103k | 15.4 |
| Opus 5.5 | $4 / $20 | high | 52 | $3.46 | 60.1k | 8.9 |
| Opus 5.5 | $4 / $20 | medium | 48 | $2.45 | 43.8k | 6.9 |
| Opus 5.5 | $4 / $20 | low | 35 | $0.98 | 19.1k | 3.0 |
| Sonnet 5.5 | $2 / $10 | max | 55 | $10.02 | 285k | 31.9 |
| Sonnet 5.5 | $2 / $10 | xhigh | 50 | $4.09 | 122k | 14.1 |
| Sonnet 5.5 | $2 / $10 | high | 41 | $1.64 | 58.4k | 6.6 |
| Sonnet 5.5 | $2 / $10 | medium | 31 | $0.78 | 30.7k | 3.6 |
| Sonnet 5.5 | $2 / $10 | low | 26 | $0.51 | 20.9k | 2.5 |
| Haiku 5.5 | $0.10 / $0.50 | max | 37 | $1.87 | 226k | 14.8 |
| Haiku 5.5 | $0.10 / $0.50 | xhigh | 35 | $1.09 | 136k | 9.4 |
| Haiku 5.5 | $0.10 / $0.50 | high | 30 | $0.66 | 88.1k | 6.3 |
| Haiku 5.5 | $0.10 / $0.50 | medium | 25 | $0.34 | 53.3k | 4.0 |
| Haiku 5.5 | $0.10 / $0.50 | low | 19 | $0.12 | 28.2k | 2.1 |

Two more workflows sit outside the gate. In pull request comments, repository owners, members and collaborators can use `/review`, `/improve`, `/describe` and `/ask` to run PR-Agent with DeepSeek (`.github/workflows/pr-agent.yml`). The job skips if `DEEPSEEK_API_KEY` is unavailable. `.github/workflows/milestones.yml` closes a milestone once its last issue is closed and its integration branch, if it has one, has merged into `dev`; it checks again when that branch's pull request into `dev` merges.

## Layers
| Layer | Tool | Catches |
|---|---|---|
| Compiler | Kotlin, `allWarningsAsErrors` | Deprecated APIs, dead conditions |
| Formatting | ktlint through Spotless, every standard rule, whole tree | Style drift |
| Static analysis | detekt with type resolution and the Compose rules; Android Lint, warnings as errors (`config/lint/lint.xml`) | Bugs; API levels against minSdk 29, manifest and resource errors |
| Architecture | Konsist (`:architecture`) | Module layering, `sharedLogic` free of Compose, source directories without the package prefix, fakes only in `testing`, no mocking library, no function that only forwards to a public `Pref`, Koin reached only through `koinInject` or `koinViewModel` at a destination, no production type named `Library` ([ADR 0002](adr/0002-module-layout-and-di.md)) |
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
| A destination's state | A ViewModel test over fakes from `testing` and a `SavedStateHandle`, with `Dispatchers.setMain` | `sharedUI/src/commonTest` or `sharedUI/src/jvmTest` |
| That a Koin graph resolves | `RepositoryModuleTest` (`sharedLogic/src/jvmTest/kotlin/di`), `KoinModulesTest` (`sharedUI/src/jvmTest`), `AndroidModuleTest` and `DesktopModuleTest` for the platform modules | the module that owns the graph |
| A screen's look | `ScreenshotTest` (Roborazzi) at compact, medium and expanded widths, light and dark | `sharedUI/src/jvmTest/kotlin/screenshots` |
| A whole user flow on desktop | A verify-tyba journey (`.agents/skills/verify-tyba`) | `.agents/skills/verify-tyba/journeys` |
| Android start-up and jank | Macrobenchmark (`./gradlew :baselineprofile:pixel6Api34BenchmarkReleaseAndroidTest`) | `baselineprofile` |
| Desktop frame time and memory of a flow | A perf journey (`journeys/perf-*.journey`, [performance](performance.md)) | `.agents/skills/verify-tyba/journeys` |
| Code that reads untrusted input | A Jazzer fuzz test | the module's `jvmTest` |

## Android host tests
The CI `tests` job runs `:sharedLogic:testAndroidHostTest` through `:sharedLogic:check` as well as `:sharedLogic:jvmTest`. Both run `sharedLogic/src/commonTest`. The Android host task proves that `commonTest` compiles and passes against the Android compilation of `sharedLogic`, but it runs on the JVM variants of Room, androidx.sqlite, bundled SQLite, QuickJS, OkHttp and the kotest engine (`sharedLogic/build.gradle.kts` substitutes them), so it does not run the Android Room runtime. The real Android artifacts cannot replace them there: Android Room has no `Room.inMemoryDatabaseBuilder` without a `Context`, which `commonTest` and `testing` call, the Android bundled driver ships only Android ABIs, and Robolectric's runner is JUnit 4 while `commonTest` binds `kotlin.test` to JUnit 5. So `sharedLogic` has no Android host tests of its own.

The Android Room path runs in `androidApp`'s unit tests on Robolectric instead (`androidApp/src/test/kotlin/library/AndroidRoomTest.kt`, run by `:androidApp:check` in the same job whenever `androidApp` or a module it depends on changed). There the classpath resolves the Android Room runtime, androidx.sqlite with its SupportSQLite API, the Android bundled driver and the Room code KSP generates for Android, and Robolectric supplies the Android framework (`Context`, `getDatabasePath`, `ConnectivityManager`, `WifiManager`). `AndroidRoomTest` opens the database as the app does, `coreModule` and `androidCoreModule` on a Koin application with the Robolectric context, writes and reads a pref through its `PrefStore`, and writes a row, reopens the database file and reads it back. The Android bundled driver loads its native library from the `androidx.sqlite.driver.bundled.path` and `androidx.sqlite.driver.bundled.name` system properties when they are set, so the unit test task points them at the host natives of the same androidx.sqlite version, unpacked from `sqlite-bundled-jvm` by `:androidApp:unpackHostSqlite`; the SQLite C code and its JNI glue are the same, only the ABI differs. Robolectric tests use JUnit 4 (`org.junit.Test`, `@RunWith(RobolectricTestRunner::class)`), which the vintage engine runs on the JUnit Platform beside the Jupiter tests; `@Config(application = Application::class)` keeps `TybaApp.onCreate` out of them. Robolectric downloads its Android framework jar from Maven Central on the first run. Cost: `:androidApp:testDebugUnitTest` takes about 81 s with the download, against about 8 s without Robolectric, and it runs beside the other modules' tests, so the job's critical path does not grow by the whole difference. An instrumented test (`androidDeviceTest`) would also run the Android ABI's native library, but it needs an emulator in CI for a gain limited to that library, so the Robolectric test is the Android check of the gate. The device's own SQLite build and a migration on a device remain a manual check.

Kover counts neither host run. `sharedLogic`'s coverage floor is the JVM run of `commonTest`; the Android host task runs the same tests again, so it is disabled for Kover (`disabledForTestTasks`) and leaves the JVM coverage the ratchet measures unchanged. `androidApp` is not in the root Kover report (`build.gradle.kts`), so `AndroidRoomTest` adds no coverage either: the only `sharedLogic` code it reaches that the JVM run does not is `androidMain`'s database builder, and measuring it would put the whole Android app under the ratchet, a separate decision. Jazzer and the preference registry's module-wide reflection scan run on `:sharedLogic:jvmTest`. The reflection scan would load Android-generated Room signatures that reference `SupportSQLiteDatabase`, which the JVM SQLite API lacks.

Cost: `:sharedLogic:testAndroidHostTest` runs in parallel with `:sharedLogic:jvmTest` (about 67 s against 87 s), so the `tests` job's critical path stays near that of `jvmTest`.

`:sharedUI:testAndroidHostTest` runs `sharedUI/src/commonTest` the same way, through `:sharedUI:check`. The run is a hybrid: Compose, Skiko, Coil and savedstate resolve to their JVM variants (`compose.desktop.currentOs` on the test classpath), the only UI host that needs no device or Robolectric, while the `androidMain` actuals (`SystemTheme`, `SystemMotion`, `TextCopier`, ...) compile against `android.jar` and run with its stubbed classes. An Android-only library that asks for `androidx.compose.ui`, `foundation`, `animation` or `material` (FileKit's `activity-compose`) gets the Compose Multiplatform module of the same name instead, because Google stopped publishing the JVM variant of those groups at 1.7. So a commonTest test that needs a real Android framework class cannot run there: the bitmap transformation test of `BackdropBlur` calls `android.graphics.Bitmap`, so it lives in `sharedUI/src/jvmTest` (`BackdropBlurTransformTest`). Likewise, the Android compilation of the shared UI links the Android actual of Material 3's `DropdownMenu`, a popup window that the JVM Material 3 of the host run lacks, so the test that opens the watch-together participants menu lives in `sharedUI/src/jvmTest` (`WatchParticipantMenuTest`). The Compose plugin hands the module's resources to the Android target only as assets, while the JVM resources library of the host run reads them from the classpath, so the host run puts the plugin's asset copy for the Android variant on its classpath. The screen goldens (Roborazzi) and the desktop-only tests stay in `jvmTest` too. Kover skips the host task, so the JVM coverage is unchanged. The shared setup is `androidHostTestOnJvmVariants` in `build-logic` (`Conventions.kt`).

SharedUI cost: `:sharedUI:testAndroidHostTest` runs in parallel with `:sharedUI:jvmTest` and took 6.6 s for 213 tests, against 2 min 50 s for the 1134 tests of `:sharedUI:jvmTest`, so the `tests` job's critical path stays with `jvmTest` and the host task adds no wall time. The source is the `tests` job of CI run 49174744100 (job 151273635973; its Gradle build took 10 m 37 s), read from the Gradle test reports the run uploaded. No run without the host task was compared.

## Screen goldens
`./gradlew :sharedUI:verifyScreenshots` (part of `check`, [ADR 0015](adr/0015-zero-findings-gate.md)) renders Feed, Library, Browse, Subscriptions, Settings and Settings › About › What's new at 411, 840 and 1440 dp, light and dark, and compares them with `sharedUI/src/jvmTest/screenshots/golden`. A failure writes the reference, the new image and a diff to `sharedUI/build/outputs/roborazzi`. After an intended change to a screen run `./gradlew :sharedUI:recordScreenshots`, look at the changed PNGs and commit them. To cover another screen add a test to `ScreenshotTest` that calls `every("name") { ...navigate... }`. Fonts, zone, locale and clock are pinned (`screenshots/fonts.conf`, the task's JVM arguments), so a golden is the same on every machine; `UiShots` (`./gradlew :desktopApp:shots`) remains the tool for looking at every screen by eye, it compares nothing.

## Fuzz tests
`sharedLogic/src/jvmTest/kotlin/fuzz` holds one Jazzer `@FuzzTest` per reader of untrusted input: HTML (ksoup), RSS, Atom and OPML, backup files, extension archives, the NewPipe import, extension index and manifest JSON, subtitles and EPUB files. A target passes the input to the parser and tolerates only the parser's documented rejection (`rejecting(...)`); any other exception is a finding.

In the normal `:sharedLogic:jvmTest` run (CI) Jazzer only replays the seeds in `sharedLogic/src/jvmTest/resources/<package>/<Class>Inputs/<method>/`, which takes seconds. To add a regression seed, copy the `crash-<sha>` file Jazzer writes into `sharedLogic` after a finding into that directory with a descriptive name, then fix the bug. Add a seed for each new input format a target should reach.

No mocking libraries: write a fake in `testing` that behaves like the real thing.

### Flows and properties
- Turbine: `flow.test { assertEquals(a, awaitItem()); ...; ensureAllEventsConsumed() }` inside `runTest`. It waits on what the flow emits, so a test does not poll, yield in a loop or collect into a list by hand.
- kotest-property runs inside `kotlin.test` (no Kotest runner): `checkAll(props(), Arb.string()) { ... }` inside `runTest`. `props()` (`sharedLogic/src/commonTest/kotlin/Property.kt`) fixes the seed and the iteration count, so a CI failure repeats locally and the test time stays flat. Keep the count low (25 to 60) when each iteration builds a `TestGraph`.
- Good properties: `decode(encode(x)) == x`, a parser fed any bytes or text only throws its own rejection type, and a value only the signer or the key holder could make is refused when changed. Examples: `PrefPropertyTest`, `BackupPropertyTest`, `OpmlPropertyTest`, `BridgePropertyTest`, `KeymapPropertyTest`.

## Hunting a bug
1. Reproduce it in a failing test at the lowest layer that shows it (unit, then UI, then journey).
2. Fix the code until the test passes, and keep the test.
3. Do not add a `waitUntil` for a row or pref Room loads. `testDatabase()` (`testing`) opens Room with `Dispatchers.Unconfined` as its query context, so a query, a write and the invalidation that re-runs a flow all run on the caller and `waitForIdle()` covers them; assert right after `setContent` and `waitForIdle()`. A `waitUntil` stays only for work the UI starts on its own, such as a network search, a recovery-code round trip or a clock-driven animation, and it states that cause in a `why:` comment. A new Room-backed screen test builds its graph with `testGraph()` and no wait; if it is flaky, the database was opened another way (`Room.databaseBuilder` without `setQueryCoroutineContext`) and that is the bug.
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
- Shrunk release builds: the `release-builds` job runs when `androidApp` or `desktopApp` (or a module they depend on) changed since it last passed. It builds the unsigned R8 Android APKs (`./gradlew :androidApp:assembleRelease`) and the ProGuard desktop jars (`./gradlew :desktopApp:proguardReleaseJars`), then a smoke test starts the shrunk desktop jars under Xvfb for 45 seconds and fails on a missing class or member (`ClassNotFoundException`, `NoClassDefFoundError`, `NoSuchMethodError` and the like) or a JVM crash. The `flatpak-arm64` job builds the arm64 Flatpak bundle on GitHub's arm64 runner when desktop build inputs or Flatpak packaging files changed since its last successful run, with its own state, so the x64 job passing does not mark it; run by hand, it keeps the bundle for seven days, to try on a real aarch64 machine. The pull request gate does not run them, so a shrink break fails a night rather than a release.
- Long fuzzing runs: `./gradlew :sharedLogic:jvmTest -Pfuzz --tests '*fuzz.*'`, every night in the nightly workflow, which keeps the corpus in the Actions cache. `-Pfuzz` sets `JAZZER_FUZZ=1`, so every `@FuzzTest` mutates inputs for `FUZZ_TIME` (`sharedLogic/src/jvmTest/kotlin/fuzz/Untrusted.kt`, 30 seconds per target; Jazzer reads the budget from the annotation, so change the constant for a longer run). Each target is its own class (Jazzer runs one fuzz test per JVM), so the fuzz run forks a JVM per class; run one target with `--tests '*DecodeBackupFuzzTest'`. Jazzer keeps its corpus in the module's `.cifuzz-corpus` directory (ignored by git), so each run continues from the last.
- Coverage: `./gradlew koverHtmlReport` for the report. `./gradlew coverageRatchet` (in CI) fails when a module's line or branch coverage drops below its floor in `config/coverage/floors.properties`. Raise the floor in the change that lifts the coverage; never lower it. Generated code (Compose resources, Room's implementations) is not counted.
