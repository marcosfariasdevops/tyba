# Testing and bug hunting

How Tyba finds bugs, and which tool to reach for. Why: [ADR 0099](adr/0099-zero-findings-every-standard-rule.md). The rule: every tool runs with its full standard rule set and the tree holds zero findings, so any finding is new and fails the build.

## Before you commit
```sh
./gradlew spotlessApply                 # ktlint, every standard rule
./gradlew :<module>:jvmTest             # the tests of the module you changed
mstack check
```
CI runs the full gate (`./gradlew check koverXmlReport` and `mstack check`) on every pull request.

## Static checks
| Check | Run | Fix |
|---|---|---|
| Compiler warnings (errors) | any compile | Use the replacement API; `@Suppress` only where none exists, with a `why:` comment |
| ktlint | `./gradlew spotlessCheck` | `./gradlew spotlessApply`, then the rest by hand |
| detekt | `./gradlew detekt` | Fix the code; no baseline |
| Android Lint | `./gradlew :androidApp:lint` | Fix the code; no baseline |
| Konsist | part of `jvmTest` | Move the code where the rule says |

## Which test to write
| You are testing | Write | Where |
|---|---|---|
| Logic in `sharedLogic` | `kotlin.test` with `runTest`, fakes from `testing` | `src/commonTest` |
| A `Flow` or `StateFlow` | Turbine (`flow.test { awaitItem() }`) | `src/commonTest` |
| A parser, a codec, a round-trip | A kotest-property test over generated input | `src/commonTest` |
| A screen's behaviour | `runComposeUiTest` (v2), by text, content description or test tag | `sharedUI/src/jvmTest` |
| A screen's look | Roborazzi at compact, medium and expanded widths | `sharedUI/src/jvmTest` |
| A whole user flow on desktop | A verify-tyba journey (`.claude/skills/verify-tyba`) | `.claude/skills/verify-tyba/journeys` |
| Android start-up and jank | Macrobenchmark (`./gradlew :baselineprofile:pixel6Api34BenchmarkReleaseAndroidTest`) | `baselineprofile` |
| Code that reads untrusted input | A Jazzer fuzz test | the module's `jvmTest` |

No mocking libraries: write a fake in `testing` that behaves like the real thing.

## Hunting a bug
1. Reproduce it in a failing test at the lowest layer that shows it (unit, then UI, then journey).
2. Fix the code until the test passes, and keep the test.
3. For a flaky test, run it in a loop (`./gradlew :<module>:jvmTest --tests <Test> --rerun`) and look for real time, unconfined dispatchers or shared state.

At runtime:
- Coroutines: run with `-Dkotlinx.coroutines.debug` and use the IntelliJ coroutine view for stuck or leaked jobs.
- Android: StrictMode and LeakCanary are on in debug builds; use the Layout Inspector (recomposition counts), the Database Inspector and the Profiler.
- Desktop: JFR and JDK Mission Control for CPU, memory and threads.

## On demand
- Mutation testing: `./gradlew :sharedLogic:pitest` runs PIT on the jvm target and writes `sharedLogic/build/reports/pitest/index.html`. It shows code the tests run but do not check. It is not part of `check` or CI. Narrow it with `-Ppitest.packages=subtitle.*,lock.*` (packages under `io.gitlab.marcosfariasdev.tyba.sharedlogic`). A full run on `sharedLogic` takes over 25 minutes on a shared machine, so run it by package. `HandoffTest`, `LoopbackRedirectTest` and `player.ControllerTest` are excluded because PIT's single-JVM runs make them fail without any mutation.
  - First score (`subtitle.*,lock.*,crash.*`, 2 minutes): 1084 mutants, 604 killed (56%), test strength 59%, line coverage 97%.
- Long fuzzing runs: Jazzer with a time budget (see #300).
- Coverage: `./gradlew koverHtmlReport`; the stage thresholds are in `mstack.toml`.
