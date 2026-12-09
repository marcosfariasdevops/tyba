# Build performance

What the build does with each recommendation of Gradle's [performance guide](https://docs.gradle.org/current/userguide/performance.html), and why. Memory settings (heaps, GC, workers, idle timeout) are tracked in #277.

## Measured

`./gradlew check` with a warm build cache (2026-11-27, 10 cores, 12 GB):

| Case | Before | After |
|---|---|---|
| New worktree, commit already built elsewhere (the CI case) | 108 s | 6 s |
| Nothing changed (same worktree) | 3 s | 3 s |

Before: `:sharedUI:jvmTest` (91 s) and `:sharedLogic:jvmTest` (55 s) always ran, because multiplatform test tasks were kept out of the cache. [ADR 0105](adr/0105-multiplatform-test-tasks-are-cached.md) caches them.

To see where time goes: `./gradlew <tasks> --profile` writes `build/reports/profile/*.html`. To see why a task missed the cache: `-Dorg.gradle.caching.debug=true`, then compare the input hashes it prints in two checkouts. Build scans (`--scan`) upload to a public service, so they are not used here.

## Settings

| Guide item | Tyba | Why |
|---|---|---|
| Recent Gradle, JDK and plugins | Gradle 9.9, JDK 25 toolchain, current AGP and Kotlin | Kept current with the catalog |
| Parallel execution | `org.gradle.parallel=true` | Modules build at the same time |
| Tooling parallelism | `org.gradle.tooling.parallel=true` | Gradle 9.4 deprecates taking it from `org.gradle.parallel` |
| Daemon | Default (on) | A CI job's Gradle calls share one daemon, which ends with the job's machine |
| Build cache | `org.gradle.caching=true`, local cache only | CI keeps the build cache in the Actions cache (`actions/cache` in `.github/actions/gradle`, [ADR 0151](adr/0151-ci-caches-gradle-with-actions-cache.md)): every run writes it; a pull request's entries are scoped to that pull request, so its next push starts from its own last build |
| Incremental custom tasks | `FetchWireproxy` and `Jmods` are `@CacheableTask`, `aboutFiles` declares its inputs and outputs | A new worktree takes downloads from the cache |
| Heap | `org.gradle.jvmargs`, `kotlin.daemon.jvmargs` | See #277 |
| No work at configuration time | `providers.exec` only for `scripts/release/changelog.sh` (a few `git` calls; `--no-tags`, so only `CHANGELOG.md`, outside packaging) | It is a configuration cache input, so it reruns on every build to check it. Cheap |
| Release version | `-PappVersion` only from the packaging scripts and `release.yml`; every other build is `0.0.0-dev` | A new tag changed the About files and every Android manifest, so it reran nearly every test and lint task; now it changes no cache key outside packaging |
| Plugins only where needed | Shared setup in `build-logic` convention plugins (ADR 0093); Spotless and Kover from the root `subprojects {}` | Every module needs Spotless, so moving it gains nothing measurable |
| Fixed dependency versions, few repositories | Every version in `gradle/libs.versions.toml`, no dynamic or `-SNAPSHOT` versions; Maven Central, Google and the plugin portal | Nothing to resolve again on each build |
| Test parallelism (`maxParallelForks`) | 1 (the default) | Measured for `sharedUI` and `sharedLogic`: 2 forks went from 43 s to 29–47 s (noisy), 3 forks made a timing test fail (`ControllerTest`). With caching, tests rarely run in full. A fork takes a worker lease, so 2 forks need 2 workers |
| `forkEvery` | Not set | A new JVM per batch only adds startup time here |
| Test reports off | Left on | Small cost, and CI failures need them |
| Fork `javac` | No Java sources | Kotlin compiles in the Kotlin daemon |

## Tasks that run every time

They are cheap (under 1 s together) and come from plugins: `kmpPartiallyResolvedDependenciesChecker`, `check*ComposeLibrariesCompatibility`, the `spotless*Check` tasks (they read every Kotlin file) and `koverVerify`.

## CI

The `ci` workflow runs on GitHub's `ubuntu-24.04` runners (4 cores, 16 GB each), with the settings of `gradle.properties` ([ADR 0146](adr/0146-github-is-the-only-forge.md)), as five jobs ([ADR 0150](adr/0150-ci-runs-static-tests-and-lint-side-by-side.md)):

- `checks` runs the commit lint, gitleaks, the doc check and the self-tests of `affected.sh` and `nightly.sh`, then `affected.sh`. On a pull request the doc check and the self-tests pass at once when it changes nothing they read ([ADR 0134](adr/0134-ci-reuses-configuration-and-skips-unaffected-self-checks.md)).
- `static` (spotless, then detekt), `tests` (`check coverageRatchet` without detekt and Android lint) and `lint` (Android lint) then run side by side, each with its own Gradle setup and cache entries. `affected.sh` picks each job's tasks from the changed files: none for a change Gradle does not read, every module for a global file, only `coverageRatchet` for the coverage floors and only `detektChecks` for the detekt config, and otherwise the touched modules, their dependents and `:testing` ([ADR 0123](adr/0123-ci-builds-only-affected-modules.md)). A job with no tasks is skipped.
- `check`, the one check branch protection requires, passes when every other job passed or was skipped.

A push to `dev` or `master` runs every module and fills the Gradle cache a new pull request starts from; each pull request then writes its own entries, which only its later pushes restore. A newer push to a pull request cancels its running jobs (`concurrency` in `ci.yml`). Each Gradle job pays its own setup (about 40 s: the JDK, the Android SDK and Gradle from the cache, then configuration) and compiles what its tasks need, so the three jobs compile `sharedLogic` and `sharedUI` each; the wall time is the longest job instead of the sum.

### Where the time goes

From the CI logs of the local Forgejo runner this repository used before ADR 0146 (2026-11-30, one worker, the build cache on the runner's volume):

| Run | Change | Gradle | Executed |
|---|---|---|---|
| 800 | merge of `dev`, every task cached | 33 s (static 22 s, check 11 s) | 106 cheap tasks that are not cacheable (Kover, lint models, jars) |
| 799 | `ci.yml` and docs only, earlier runs of the build-logic change cancelled | 10 min 31 s | `:sharedLogic:jvmTest` 326 s, `:sharedUI:jvmTest` 109 s, `:sharedUI:verifyScreenshots` 65 s |
| 767 | `sharedLogic` and `sharedUI` sources | 16 min 31 s | those three, plus Android lint of `sharedUI` and `sharedLogic` (about 55 s each) |

With `affected.sh` (#453 and two throwaway pull requests on top of it):

| Run | Change | Job | Gradle tasks |
|---|---|---|---|
| 806 | `ci.yml`, build files, scripts (global) | 70 s | 128 static, 266 check, all cached but `:testing:jvmTest` |
| 807 | one doc | 9 s | none |
| 808 | `desktopApp/build.gradle.kts` | 54 s | 51 static, 111 check (`:testing:jvmTest` ran, the rest from cache) |

A job's time is its cache misses. What `affected.sh` saves is the tasks a change cannot affect: `./gradlew --dry-run` plans 412 tasks for `check coverageRatchet` and 204 for a `desktopApp` change (`:testing:check :desktopApp:check coverageRatchet`); a docs-only change plans none. `coverageRatchet` still needs every measured module's tests, which come from the cache when the change leaves them alone.

### Configuration cache and the seconds-long checks

A CI job checks out anew, so its first Gradle call configures ("no cached configuration is available", 2 to 7 s); the job's calls run different task sets, so each one configured. `setup-gradle` never carried the configuration cache between runs, even with the `GRADLE_ENCRYPTION_KEY` secret of [ADR 0149](adr/0149-ci-keeps-the-configuration-cache.md) (#554); `actions/cache` now keeps the project's `.gradle/configuration-cache` and `build-logic/convention/build` with its execution history (`build-logic/.gradle/<version>/executionHistory`), encrypted with that key ([ADR 0151](adr/0151-ci-caches-gradle-with-actions-cache.md)). Spotless's default line endings had made every configuration read `.git/HEAD` (through JGit), so a new commit invalidated the entry; it now writes LF.

The doc check (1.6 s), `affected-test.sh` (3.5 s) and `nightly-test.sh` (0.5 s) ran in every job on the local runner, about 5 s of each cached job; on a pull request they now pass at once unless it changes a file they read.

The spotless call runs before detekt so a formatting finding fails in seconds rather than after the compiles detekt's type resolution needs. Of the 22 failed runs from 760 to 885 whose log names a failing task, one (820) failed on spotless; the rest failed on detekt findings, tests, Android lint or the coverage ratchet. The extra call costs about a second.

### detekt's compiler errors

The type-resolved detekt tasks logged "There were N compiler errors found during analysis" (85 for `:sharedLogic:detektMainJvm`, 66 for `:sharedUI:detektMainJvm`). The classpath is complete; with `debug = true` the errors are:

- 45 `unresolved reference 'serializer'` and the 34 type-inference errors that follow from them: detekt 2.0 (alpha.6 and alpha.7) loads no compiler plugin, so kotlinx.serialization's generated members never resolve, and `-Xplugin` in `freeCompilerArgs` is ignored (detekt#7531, open).
- `expect and corresponding actual are declared in the same module`: detekt analyses `commonMain` and the platform source set as one module. The generated `actual`s (KSP's Room constructor, the Compose resource accessors) are now left out of detekt's sources, which takes 85 to 81 and 66 to 51; the hand-written `expect`/`actual` pairs remain.

Rules that need a resolved type skip the expressions these errors touch; the rest report as before.

### Nightly

The nightly (`.github/workflows/nightly.yml`) runs its jobs side by side: `fuzz` every night, `release-builds` and `pitest` only when `dev` changed the modules they cover since they last passed ([ADR 0125](adr/0125-nightly-runs-what-changed-within-a-budget.md), [ADR 0146](adr/0146-github-is-the-only-forge.md)). From the job logs of the local runner (2026-11-30):

| Run | Job | Time | What it spent |
|---|---|---|---|
| 815 (before #459) | `fuzz` | 13 min 49 s | 11 targets of 31 s each, plus 1 min of empty JVM forks before them and 5 min after |
| 815 | `release-builds` | 2 s | failed on `keytool -q` |
| 815 | `pitest (library.*)` | 60 min, cut off | coverage of all 5624 test classes 327 s, then 2439 units and 136 TIMED_OUT minions |
| 815 | `pitest (player.*)` | 32 min, cancelled | coverage 303 s, 246 TIMED_OUT minions |
| 825 | `fuzz` | 7 min 39 s | only the fuzz classes fork; the corpus carries over |
| 825 | `release-builds` | 6 min 6 s | `assembleRelease` 3 min 8 s, `proguardReleaseJars` 1 min 26 s, smoke test 45 s |
| 835 | `pitest (subtitle-lock-crash)` | 179 s | coverage of its own packages' tests 2 s |
| 835 | `pitest (trackers)` | 284 s | coverage 1 s |
| 835 | `pitest (library-a-e)` | 737 s, cut off by the budget | coverage 26 s, then about 25 TIMED_OUT minions a minute |
| 850 | `pitest (player)` | 821 s | 2443 mutants (5335 when the tests were mutated too), coverage 5 s |
| 850 | `pitest (subtitle-lock-crash)` | 98 s | 618 mutants |
| 850 | `pitest (trackers)` | 96 s | 737 mutants |
| 850 | `pitest (library-a-e)` | 185 s, cut off by the budget | 311 units (596 with the test classes) |
| 854 | `pitest (library-a-e)` | 20 min, cut off by the budget | 311 units, 192 TIMED_OUT minions; `library.*` left the nightly |

Run 835's timeouts were mutants of test classes: a package glob such as `library.A*` also matched `AutoCategoryTest`, and a mutated test helper hangs. A local run on `library.AutoCategory*` timed out 135 of 162 minions; `--mutableCodePaths` now limits PIT to the main classes. PIT also leaves out Room's `*_Impl` and kotlinx.serialization's `$$serializer` classes, and a timeout costs 2 s plus the test time instead of 4 s.

Timeouts: `fuzz` 30 min, `release-builds` 30 min, `pitest` 50 min (a 40-minute budget plus setup).

### Memory

The CI job runs on its own 16 GB machine with the settings of `gradle.properties` (four workers, the Kotlin daemon): a full `./gradlew --no-build-cache --rerun-tasks check koverXmlReport` peaked at 7.0 GB with them (2026-11-27). On CI only, `.github/actions/gradle` gives the Kotlin daemon 4 GB instead of 1536 MB: full-module runs ran it out of heap compiling `sharedUI` (#535). Local builds share the developer's 12 GB machine with the desktop, the emulator and other agents, so `tyba-gradle` runs one at a time; two at once had the OOM killer take a Gradle daemon. A test fork holds a worker lease, so a second fork needs a second worker, which lets lint or another test JVM run beside the forks.
