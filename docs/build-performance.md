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
| Configuration cache | `org.gradle.configuration-cache=true` | A second run with the same inputs skips configuration (about 5 s) |
| Incremental custom tasks | `FetchWireproxy` and `Jmods` are `@CacheableTask`, `aboutFiles` declares its inputs and outputs | A new worktree takes downloads from the cache |
| Heap | `org.gradle.jvmargs`, `kotlin.daemon.jvmargs` | See #277 |
| No work at configuration time | `providers.exec` only for `scripts/release/changelog.sh` (a few `git` calls; `--no-tags`, so only `CHANGELOG.md`, outside packaging) | It is a configuration cache input, so it reruns on every build to check it. Cheap |
| Release version | `-PappVersion` only from the packaging scripts and `release.yml`; every other build is `0.0.0-dev` | A new tag changed the About files and every Android manifest, so it reran nearly every test and lint task; now it changes no cache key outside packaging |
| Plugins only where needed | Shared setup in `build-logic` convention plugins (ADR 0093); Spotless and Kover from the root `subprojects {}` | Every module needs Spotless, so moving it gains nothing measurable |
| Fixed dependency versions, few repositories | Every version in `gradle/libs.versions.toml`, no dynamic or `-SNAPSHOT` versions; Maven Central, Google and the plugin portal | Nothing to resolve again on each build |
| Test parallelism (`maxParallelForks`) | 1 (the default) | Measured for `sharedUI` and `sharedLogic`: 2 forks went from 43 s to 29–47 s (noisy), 3 forks made a timing test fail (`ControllerTest`). With caching, tests rarely run in full. Measure again once the flaky tests (#274, #276) are fixed |
| `forkEvery` | Not set | A new JVM per batch only adds startup time here |
| Test reports off | Left on | Small cost, and CI failures need them |
| Fork `javac` | No Java sources | Kotlin compiles in the Kotlin daemon |

## Tasks that run every time

They are cheap (under 1 s together) and come from plugins: `kmpPartiallyResolvedDependenciesChecker`, `check*ComposeLibrariesCompatibility`, the `spotless*Check` tasks (they read every Kotlin file) and `koverVerify`.

## CI

One check job runs the commit lint, gitleaks and the doc check, then the static step (`./gradlew --continue spotlessCheck detektChecks`) and `./gradlew --continue check coverageRatchet`; a `WIP:` pull request stops after the doc check ([ADR 0122](adr/0122-ci-skips-gradle-on-wip-and-master-pushes.md)). It stays one job:

- The runner has one slot (`capacity: 1`), so separate jobs run one after another. Each would start its own container, check out, install the tools and configure Gradle again, without the daemon the first step left behind.
- `ci / check (pull_request)` is the required check on `dev` and `master`. A path filter that skips it leaves pull requests waiting on a check that never reports.
- With the tests cached, a job only runs the tests of the modules a change touches, which is what a split per module would have given.

- The static step runs in the same job and daemon as `check`, so it costs no extra container or configuration, and `check` finds its tasks up to date.

Split it again if the runner gets more slots and the memory for them.

### Memory

The job shares the 12 GB machine with the desktop, the emulator and local Gradle daemons, and its container is the first the OOM killer picks (`--oom-score-adj=500`): 8 of 63 runs before #314 ended with "Gradle build daemon disappeared unexpectedly". The runner now caps the container at 6 GB (`--memory=6g --memory-swap=6g`), so the job, not the machine, runs out: with two workers the daemon (3.2 GB) was killed while `:sharedLogic:jvmTest` and `:sharedUI:jvmTest` ran side by side (#417). So the job runs with one worker and compiles Kotlin inside the Gradle daemon (`GRADLE_OPTS` in `.forgejo/workflows/ci.yml`); local builds keep four workers and the Kotlin daemon.

`./gradlew --no-build-cache --rerun-tasks check koverXmlReport` in the CI image (2026-11-27, peak anonymous memory of the container, sampled every second):

| Setting | Peak memory | Time |
|---|---|---|
| 4 workers, Kotlin daemon | 7.0 GB | 213 s |
| 2 workers, Kotlin in-process | 5.6 GB | 231 s |

A pull request build takes most tasks from the cache, so it loses less than those 18 s.
