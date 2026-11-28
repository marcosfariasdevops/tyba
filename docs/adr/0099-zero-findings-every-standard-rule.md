# 0099: Zero findings, every standard rule

Status: accepted, 2026-11-27. Issue #290. Amended by [0108](0108-detekt-finds-bugs-not-style.md) for detekt (bug-finding rule sets only), [0109](0109-android-lint-on-the-kmp-libraries.md) for Android Lint (Android targets only, no release-feed rules) and [0110](0110-one-gate-for-every-module.md) for coverage, PIT and fuzzing.

## Context
Tyba had tests, Kover coverage and ktlint, but nothing else looked for bugs before a user did. A fresh compile printed 601 compiler warnings that nobody read, so a new one could not be seen. Among them were conditions that are always true and an unused expression, which are the kind of warning that points at a real bug. ktlint ran with 13 standard rules turned off and only on the files a change touched. Architecture rules (no function that only forwards to a Pref, string resources, settings search) were regexes over source files.

## Decision
Every tool runs with its full standard rule set, and the codebase holds zero findings. There are no baseline files and no rules turned off to fit today's code. A tool joins the CI gate (`./gradlew check`) once its count reaches zero, and from then on any finding fails the build. Fixing a finding beats suppressing it: a `@Suppress` is only allowed where no fix exists, and it carries a `why:` comment.

| Layer | Tool | Catches | Issue |
|---|---|---|---|
| Compiler | Kotlin, `allWarningsAsErrors` | Deprecated APIs, dead conditions, redundant null handling | #291 |
| Formatting | ktlint (Spotless), every standard rule, the whole tree | Style drift that hides real diffs | #292 |
| Static analysis | detekt with the Compose rules, with type resolution ([0108](0108-detekt-finds-bugs-not-style.md)) | Swallowed exceptions, unsafe `!!`, hard-coded dispatchers, implicit locales, Compose effect misuse | #293, #351 |
| Static analysis | Android Lint, warnings as errors | API levels against minSdk 26, manifest and resource errors | #294 |
| Architecture | Konsist | Breaks of the rules the ADRs set: module boundaries, package layout, no source code ([0003](0003-extension-trust.md)) | #295 |
| Unit and integration | kotlin.test, kotlinx-coroutines-test, fakes in `testing` | Logic bugs; no mocks (the `no-mocks` check) | - |
| Flows | Turbine | Missed, duplicated or late emissions | #296 |
| Properties | kotest-property | Edge cases in parsers, round-trips and encodings | #296 |
| UI | Compose `runComposeUiTest` (v2) | Behaviour of screens, headless on the JVM | - |
| Visual | Roborazzi, per window size class | Layout regressions across the M3 adaptive breakpoints | #297 |
| End to end | verify-tyba journeys, Macrobenchmark, baseline profile | Whole-app flows on desktop; Android start-up and jank | - |
| Runtime | StrictMode, LeakCanary (Android debug) | Disk or network on the main thread, leaked Activities | #298 |
| Coverage | Kover, a floor per module that only goes up (`coverageRatchet`) | Code no test runs | #350 |
| Test strength | PIT (nightly, sharedLogic) | Code the tests run but do not check | #299 |
| Fuzzing | Jazzer (seeds in `check`, fuzzing nightly) | Crashes on untrusted input: extension responses, HTML, backups | #300 |

The order of the rollout: compiler, then ktlint (both touch the whole tree, so they land one after the other), then the rest in parallel.

## Consequences
- A warning or finding in a pull request is new by definition, so the reviewer and CI see it.
- The first pass of each tool is a large change across many files. Each lands in its own pull request so it can be reviewed, and the tree-wide ones land one at a time to avoid conflicts.
- Upgrading a tool can bring new rules and new findings. The upgrade fixes them in the same pull request.
- `ratchetFrom` goes, so `spotlessCheck` reads the whole tree, not only the files a change touches.

## Alternatives
- Baseline files (detekt, Lint) or a ratchet: rejected. They keep the old findings forever and teach that findings can wait.
- Fewer tools: each layer above catches a kind of bug the others cannot see. Each is cheap to run; most are cached by Gradle ([0105](0105-multiplatform-test-tasks-are-cached.md)).
- Mocking libraries (MockK): rejected, as before. Fakes in `testing` exercise real behaviour.
