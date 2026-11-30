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
| Daemon | Default (on) | CI runs one Gradle call per job, so the daemon ends with its container |
| Build cache | `org.gradle.caching=true`, local cache only | One machine runs the builds and the CI runner. CI keeps its Gradle home in the `forgejo-ci-cache` volume (`GRADLE_USER_HOME=/ci-cache/gradle`), so its cache lasts between jobs |
| Configuration cache | `org.gradle.configuration-cache=true`; CI keeps the project cache dir on its cache volume ([ADR 0134](adr/0134-ci-reuses-configuration-and-skips-unaffected-self-checks.md)) | A second run with the same inputs skips configuration (about 5 s a call). Spotless writes LF line endings (`lineEndings = UNIX`, what its git-attributes default resolved to), so configuring reads no git state and a new commit keeps the entry |
| Incremental custom tasks | `FetchWireproxy` and `Jmods` are `@CacheableTask`, `aboutFiles` declares its inputs and outputs | A new worktree takes downloads from the cache |
| Heap | `org.gradle.jvmargs`, `kotlin.daemon.jvmargs` | See #277 |
| No work at configuration time | `providers.exec` only for `scripts/release/changelog.sh` (a few `git` calls; `--no-tags`, so only `CHANGELOG.md`, outside packaging) | It is a configuration cache input, so it reruns on every build to check it. Cheap |
| Release version | `-PappVersion` only from the packaging scripts and `release.yml`; every other build is `0.0.0-dev` | A new tag changed the About files and every Android manifest, so it reran nearly every test and lint task; now it changes no cache key outside packaging |
| Plugins only where needed | Shared setup in `build-logic` convention plugins (ADR 0093); Spotless and Kover from the root `subprojects {}` | Every module needs Spotless, so moving it gains nothing measurable |
| Fixed dependency versions, few repositories | Every version in `gradle/libs.versions.toml`, no dynamic or `-SNAPSHOT` versions; Maven Central, Google and the plugin portal | Nothing to resolve again on each build |
| Test parallelism (`maxParallelForks`) | 1 (the default) | Measured for `sharedUI` and `sharedLogic`: 2 forks went from 43 s to 29–47 s (noisy), 3 forks made a timing test fail (`ControllerTest`). With caching, tests rarely run in full. In CI a fork takes a worker lease, so 2 forks need 2 workers: run 902 (2 workers, 2 forks for both modules' `jvmTest`) was OOM-killed at 6.1 GB, see Memory |
| `forkEvery` | Not set | A new JVM per batch only adds startup time here |
| Test reports off | Left on | Small cost, and CI failures need them |
| Fork `javac` | No Java sources | Kotlin compiles in the Kotlin daemon |

## Shared with CI

On the machine that hosts the runner, local builds use the runner's build cache as their own local cache: `scripts/dev/setup.sh` installs `~/.gradle/init.d/tyba-shared-build-cache.init.gradle.kts` (from `scripts/dev/`), which points the `tyba` build's local cache at `build-cache-1` in CI's Gradle home on the `forgejo-ci-cache` volume (the build cache under the mountpoint `podman volume inspect forgejo-ci-cache` prints; the runner sets `GRADLE_USER_HOME=/ci-cache/gradle`). Both sides run the same JDK (Temurin 25.0.5.1), and the cacheable tasks are relocatable, so a task CI ran is a hit locally and the reverse. Remove the init script to go back to `~/.gradle/caches/build-cache-1`.

Measured (2026-11-30): the head of a pull request CI had just passed (run 1081), checked out in another worktree, `tyba-gradle :sharedLogic:compileKotlinJvm :sharedUI:compileKotlinJvm :sharedLogic:jvmTest :sharedUI:jvmTest --build-cache` took 20 s. Every cacheable task came from the cache (13 of 13: the `build-logic` compile, KSP, the main and test compiles of `extension-api`, `testing`, `sharedLogic` and `sharedUI`, and both `jvmTest`); the 29 that ran are the cheap ones that are not cacheable (jars, Compose resource generation, `aboutFiles`, the checkers below). CI took 326 s for `:sharedLogic:jvmTest` alone when it missed. No task needed a path-sensitivity or relocatability fix.

## Tasks that run every time

They are cheap (under 1 s together) and come from plugins: `kmpPartiallyResolvedDependenciesChecker`, `check*ComposeLibrariesCompatibility`, the `spotless*Check` tasks (they read every Kotlin file) and `koverVerify`.

## CI

One check job runs the commit lint, gitleaks, the doc check and the self-tests of `affected.sh` and `nightly.sh`, then the spotless, static and gradle steps; a `WIP:` pull request stops before Gradle ([ADR 0122](adr/0122-ci-skips-gradle-on-wip-and-master-pushes.md)). The doc check and the self-tests pass at once when the pull request changes nothing they read ([ADR 0134](adr/0134-ci-reuses-configuration-and-skips-unaffected-self-checks.md)). `scripts/ci/affected.sh` picks the Gradle steps' tasks from the changed files: none for a change Gradle does not read, `spotlessCheck`, `detektChecks` and `check coverageRatchet` for a global file, and otherwise the same tasks of the touched modules, their dependents and `:testing` ([ADR 0123](adr/0123-ci-builds-only-affected-modules.md)). A newer event for the pull request cancels the running job (`concurrency` in `ci.yml`). It stays one job:

- The runner has one slot (`capacity: 1`), so separate jobs run one after another. Each would start its own container, check out, install the tools and configure Gradle again, without the daemon the first step left behind.
- `ci / check (pull_request)` is the required check on `dev` and `master`. A path filter on the workflow leaves pull requests waiting on a check that never reports, so the job skips its Gradle steps instead.
- The static step runs in the same job and daemon as `check`, so it costs no extra container or configuration, and `check` finds its tasks up to date.

### Where the time goes

From the CI logs (2026-11-30), with the build cache in the runner's `/ci-cache/gradle`:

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

A job's time is its cache misses. The heap and worker settings stay as measured under Memory: the runner's 6 GB cap, not speed, sets them. What `affected.sh` saves is the tasks a change cannot affect: `./gradlew --dry-run` plans 412 tasks for `check coverageRatchet` and 204 for a `desktopApp` change (`:testing:check :desktopApp:check coverageRatchet`); a docs-only change plans none. `coverageRatchet` still needs every measured module's tests, which come from the cache when the change leaves them alone.

Split it again if the runner gets more slots and the memory for them.

### Configuration cache and the seconds-long checks

Each Gradle call configured from scratch ("no cached configuration is available", 2 to 7 s a call) because the configuration cache lives in the project's `.gradle`, which each container checked out anew. The checkout path is the same in every job (`/workspace/marcosfariasdev/tyba`), so the entry carries over once the project cache dir lives on the cache volume (`-Dorg.gradle.projectcachedir=/ci-cache/gradle-project`). The job's first call still configures: it finds `build-logic`'s outputs missing in the new checkout ("an input to task ':build-logic:convention:processResources' has changed"), and keeping build-logic's own project cache on the volume too did not change that (runs 901 and 905). The calls after it reuse the entry. Spotless's default line endings had made every configuration read `.git/HEAD` (through JGit), so a new commit invalidated the entry; it now writes LF. To start over, delete `/ci-cache/gradle-project` on the cache volume.

| Run | Case | Job | Gradle calls (spotless, static, check) |
|---|---|---|---|
| 888 (before) | every task cached, configured each call | 44 s | –, 20 s (spotless and detekt), 11 s |
| 900 | same head again, configuration reused by the static and check calls | 33 s | 9 s, 5 s, 7 s |
| 905 | next commit, same build files: reused by the static and check calls | 33 s | 9 s, 5 s, 7 s |

The doc check (1.6 s), `affected-test.sh` (3.5 s) and `nightly-test.sh` (0.5 s) ran in every job, about 5 s of each cached job; they now pass at once unless the pull request changes a file they read. A pull request that changes one file none of them reads: run 807 (one doc, before) took 9.3 s, 6.2 s of it from gitleaks to the affected step; run 907 (a packaging script) took 5.3 s, 1.6 s of it there.

The spotless call runs before detekt so a formatting finding fails in seconds rather than after the compiles detekt's type resolution needs. Of the 22 failed runs from 760 to 885 whose log names a failing task, one (820) failed on spotless; the rest failed on detekt findings, tests, Android lint or the coverage ratchet. The extra call costs about a second (the gap between two calls in runs 900 and 905); the daemon start and the job's one configuration it carries were the static call's before, so a cached job went from 44 s to 33 s with it.

### detekt's compiler errors

The type-resolved detekt tasks logged "There were N compiler errors found during analysis" (85 for `:sharedLogic:detektMainJvm`, 66 for `:sharedUI:detektMainJvm`). The classpath is complete; with `debug = true` the errors are:

- 45 `unresolved reference 'serializer'` and the 34 type-inference errors that follow from them: detekt 2.0 (alpha.6 and alpha.7) loads no compiler plugin, so kotlinx.serialization's generated members never resolve, and `-Xplugin` in `freeCompilerArgs` is ignored (detekt#7531, open).
- `expect and corresponding actual are declared in the same module`: detekt analyses `commonMain` and the platform source set as one module. The generated `actual`s (KSP's Room constructor, the Compose resource accessors) are now left out of detekt's sources, which takes 85 to 81 and 66 to 51; the hand-written `expect`/`actual` pairs remain.

Rules that need a resolved type skip the expressions these errors touch; the rest report as before.

### Nightly

The nightly (`.forgejo/workflows/nightly.yml`) shares the runner with pull request CI, so it runs only the jobs whose modules `dev` changed since they last passed and keeps each within a timeout ([ADR 0125](adr/0125-nightly-runs-what-changed-within-a-budget.md)). From the job logs (2026-11-30):

| Run | Job | Time | What it spent |
|---|---|---|---|
| 815 (before #459) | `fuzz` | 13 min 49 s | 11 targets of 31 s each, plus 1 min of empty JVM forks before them and 5 min after |
| 815 | `release-builds` | 2 s | failed on `keytool -q` |
| 815 | `pitest (library.*)` | 60 min, cut off | coverage of all 5624 test classes 327 s, then 2439 units and 136 TIMED_OUT minions |
| 815 | `pitest (player.*)` | 32 min, cancelled | coverage 303 s, 246 TIMED_OUT minions |
| 825 | `fuzz` | 7 min 39 s | only the fuzz classes fork; the corpus in `/ci-cache` carries over |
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

Timeouts: `fuzz` 12 min, `release-builds` 15 min, `pitest` 25 min (a 20-minute budget plus setup), so a night where everything changed holds the runner under an hour, and a night without changes for about a minute of checkouts.

### Memory

The job shares the 12 GB machine with the desktop, the emulator and local Gradle daemons, and its container is the first the OOM killer picks (`--oom-score-adj=500`): 8 of 63 runs before #314 ended with "Gradle build daemon disappeared unexpectedly". The runner now caps the container at 6 GB (`--memory=6g --memory-swap=6g`), so the job, not the machine, runs out: with two workers the daemon (3.2 GB) was killed while `:sharedLogic:jvmTest` and `:sharedUI:jvmTest` ran side by side (#417). So the job runs with one worker and compiles Kotlin inside the Gradle daemon (`GRADLE_OPTS` in `.forgejo/workflows/ci.yml`); local builds keep four workers and the Kotlin daemon. The job's last step (`scripts/ci/memory.sh report`) prints the container's peak anonymous memory, sampled every second from the first step, and its OOM kills.

| Run (2026-11-30) | Setting | Peak anonymous memory | Result |
|---|---|---|---|
| 898 | 1 worker, `sharedLogic` and `sharedUI` tests not cached | 4.3 GB | `:sharedLogic:jvmTest` 295 s, `:sharedUI:jvmTest` 76 s, `:sharedUI:verifyScreenshots` 40 s, job 10 min 28 s |
| 902 | 2 workers, `maxParallelForks = 2` for both `jvmTest` tasks, same change | 6.1 GB | daemon OOM-killed 70 s into `:sharedLogic:jvmTest`, beside `:sharedUI:lintAnalyzeAndroidMain` |

A test fork holds a worker lease, so a second fork needs a second worker, and a second worker lets lint or another test JVM run beside the forks. One worker stays until the runner has more memory.

`./gradlew --no-build-cache --rerun-tasks check koverXmlReport` in the CI image (2026-11-27, peak anonymous memory of the container, sampled every second):

| Setting | Peak memory | Time |
|---|---|---|
| 4 workers, Kotlin daemon | 7.0 GB | 213 s |
| 2 workers, Kotlin in-process | 5.6 GB | 231 s |

A pull request build takes most tasks from the cache, so it loses less than those 18 s.
