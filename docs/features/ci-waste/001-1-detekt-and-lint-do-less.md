---
id: 001.1
title: check drops the plain detekt task and androidApp's test variants from lint and detekt; one detektChecks task
wave: 001
depends_on: []
---

## Goal
`check` does less repeated static work, with no rule lost:
- The plain `detekt` task leaves `check`. It skips every rule that needs types, and the type-resolved tasks (`detektMainJvm`, `detektTestJvm`, `detektMainAndroid`, `detektMain`, `detektTest`, `detektDebug`, `detektNonMinifiedRelease`) already cover every source directory with all rules. Every `src/*` directory of every module is compiled by one of them: `androidApp` has only `src/main` and `src/debug` (`detektDebug`), `baselineprofile` only `src/main` (`detektNonMinifiedRelease`), the KMP modules `commonMain`/`jvmMain`/`androidMain`/`commonTest`/`jvmTest` (`detektMainJvm`, `detektMainAndroid`, `detektTestJvm`), the JVM modules `main`/`test` (`detektMain`, `detektTest`).
- `androidApp` lint stops analysing the debug unit-test and android-test components (`lintAnalyzeDebugUnitTest`, `lintAnalyzeDebugAndroidTest` and their lint models). `androidApp` has no test sources at all, so they analyse nothing of ours. For the same reason the `androidApp` detekt tasks of those components (`detektDebugUnitTest`, `detektDebugAndroidTest`, if they exist) leave `check`.
- A new lifecycle task `detektChecks` in every module with detekt runs exactly the detekt tasks `check` runs. Wave 002 calls `./gradlew --continue spotlessCheck detektChecks` as CI's fast static step before `check`, so this name is a contract.

## Scope
In: `build-logic/convention/src/main/kotlin/DetektPlugin.kt`, the `android { lint { } }` block of `androidApp/build.gradle.kts`, the detekt and lint rows of `docs/testing.md`.
Not in: `.forgejo/workflows/ci.yml` (plan 002.1), detekt rules or `config/detekt/detekt.yml`, lint of the KMP libraries, `docs/build-performance.md` (other plans edit it).

## Files
- `build-logic/convention/src/main/kotlin/DetektPlugin.kt`
- `androidApp/build.gradle.kts`
- `docs/testing.md`

## Steps
1. Before changing anything, record the current graph so you can compare: `mkdir -p build && tyba-gradle :androidApp:check :sharedLogic:check --dry-run --console=plain > build/before-check.txt` and look for `detekt SKIPPED`, `lintAnalyzeDebugUnitTest`, `lintAnalyzeDebugAndroidTest`, `detektDebugUnitTest`, `detektDebugAndroidTest` in it.
2. `DetektPlugin.kt`:
   - In the `typeResolved` filter, also drop, for the Android app only, every task whose name ends in `UnitTest` or `AndroidTest` (`androidApp && (it.name.contains("Release") || it.name == "detektMain" || it.name == "detektTest" || it.name.endsWith("UnitTest") || it.name.endsWith("AndroidTest"))`). Extend the existing `why:` comment: androidApp has no test sources, so its test components' tasks only resolve and compile empty variants.
   - Register the lifecycle task and wire `check` to it instead of the plain task. The detekt Gradle plugin (`dev.detekt` 2.0.0-alpha.6) adds the plain `detekt` TaskProvider to `check` itself through `tasks.matching { it.name == "check" }.configureEach { dependsOn(detektTaskProvider) }`, registered when `pluginManager.apply("dev.detekt")` runs, so a configure action registered after it runs after it. Replace `tasks.named("check") { dependsOn(typeResolved) }` with:
     ```kotlin
     val detektChecks = tasks.register("detektChecks") {
         group = "verification"
         description = "Runs every detekt task that check runs: the type-resolved ones."
         dependsOn(typeResolved)
     }
     // why: the plain detekt task skips every rule that needs types, and the type-resolved tasks run every rule on every source set, so in check it only repeated their work (#438)
     tasks.named("check") { setDependsOn(dependsOn.filterNot { it is TaskProvider<*> && it.name == "detekt" } + detektChecks) }
     ```
     (import `org.gradle.api.tasks.TaskProvider`). The same `setDependsOn(dependsOn.filterNot { it is TaskProvider<*> && ... })` pattern is already used in `androidApp/build.gradle.kts` for the release unit tests, so it is known to work with this Gradle version.
   - Update the class KDoc: `check` runs only the type-resolved tasks (through `detektChecks`); the plain `detekt` task still exists for a quick run by hand but is not part of `check`.
3. `androidApp/build.gradle.kts`, inside `android { }`: add
   ```kotlin
   // why: androidApp has no test sources (only src/main and src/debug), so lint's unit-test and android-test analyses of the debug variant read nothing of ours (#438)
   lint { ignoreTestSources = true }
   ```
   AGP 9.5's `LintTaskManager` reads `ignoreTestSources` when it attaches the test components to a variant's lint, so the two analysis tasks and their lint models should disappear. The convention plugin's `strictLint` (warnings as errors, `config/lint/lint.xml`) stays untouched; this block only adds one option. Do not disable the unit-test component itself: `androidComponents.beforeVariants` enables it on purpose (Compose Preview, #348, see the comment there).
4. Check the new graph: `tyba-gradle :androidApp:check :sharedLogic:check --dry-run --console=plain > build/after-check.txt`. If `lintAnalyzeDebugUnitTest` or `lintAnalyzeDebugAndroidTest` are still there, `ignoreTestSources` does not remove them in this AGP; then also disable the android-test component of androidApp in the existing `androidComponents { beforeVariants { ... } }` block with `it.deviceTests[com.android.build.api.variant.DeviceTestBuilder.ANDROID_TEST_TYPE]?.enable = false` (the baseline profile module is a separate `com.android.test` module and does not need androidApp's own androidTest component), and report in the PR that the unit-test analysis could not be removed without breaking #348. Never disable a lint analysis task with `enabled = false`: the report task reads its output.
5. `docs/testing.md`, static checks table:
   - detekt row: the command becomes `./gradlew detektChecks` (every type-resolved task `check` runs: `detektMainJvm`, `detektTestJvm`, `detektMainAndroid`, `detektMain`, `detektTest`, `detektDebug`, ...; Android app: the debug variant, no test variants). Replace "The plain task skips every rule that needs types, so `check` runs both." with: the plain `./gradlew detekt` skips every rule that needs types, so `check` leaves it out and runs only the type-resolved tasks. Keep the rest of the row as is.
   - Lint paragraph under the table: add one sentence that `androidApp` lint ignores test sources (it has none), so it analyses the debug variant only.
6. `./gradlew spotlessApply` (as `tyba-gradle spotlessApply`), then commit: `build(detekt): drop the plain detekt task from check, add detektChecks` and `build(android): lint and detekt skip androidApp's empty test variants` (one commit per step is fine; the hook adds `Refs #438`).

## Acceptance
```sh
mkdir -p build
tyba-gradle :sharedLogic:check :sharedUI:check :androidApp:check :desktopApp:check :baselineprofile:check --dry-run --console=plain > build/ci-waste-check.txt
! grep -E '^:[A-Za-z-]+:detekt SKIPPED$' build/ci-waste-check.txt
grep -q '^:sharedLogic:detektMainJvm SKIPPED$' build/ci-waste-check.txt
grep -q '^:sharedLogic:detektTestJvm SKIPPED$' build/ci-waste-check.txt
grep -q '^:sharedUI:detektMainAndroid SKIPPED$' build/ci-waste-check.txt
grep -q '^:androidApp:detektDebug SKIPPED$' build/ci-waste-check.txt
grep -q '^:desktopApp:detektMain SKIPPED$' build/ci-waste-check.txt
grep -q '^:desktopApp:detektTest SKIPPED$' build/ci-waste-check.txt
grep -q '^:baselineprofile:detektNonMinifiedRelease SKIPPED$' build/ci-waste-check.txt
! grep -E '^:androidApp:(lintAnalyzeDebugAndroidTest|detektDebugUnitTest|detektDebugAndroidTest) SKIPPED$' build/ci-waste-check.txt
tyba-gradle detektChecks --dry-run --console=plain | grep -q '^:extension-api:detektMainJvm SKIPPED$'
tyba-gradle :androidApp:lint :androidApp:detektDebug
tyba-gradle :sharedLogic:detektMainJvm :sharedLogic:detektTestJvm
tyba-gradle spotlessCheck
```
(`lintAnalyzeDebugUnitTest` is not asserted absent, because step 4 allows keeping it when only the #348 workaround needs it; check it by hand and say in the PR whether it went.)

## Risks
- A change to `build-logic` changes the cache key of every task its plugins configure, so the first CI run after the merge reruns everything once (ADR 0105).
- If the detekt plugin adds the plain task to `check` some other way than a TaskProvider (a task object or a name string), the filter does not remove it and the first `! grep` fails: inspect `tasks.named("check").get().dependsOn` with a `println` in a scratch run, and filter that form too.
- Some `detekt*` task name above may differ in this detekt alpha (for example a KMP module without `detektMainAndroid`): take the real names from `build/before-check.txt` and fix the acceptance greps to the names that exist, keeping their intent (every source set still has one type-resolved task in `check`).
