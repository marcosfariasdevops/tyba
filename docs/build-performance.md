# Build performance

What the build does with each recommendation of Gradle's [performance guide](https://docs.gradle.org/current/userguide/performance.html), and why. Memory settings (heaps, GC, workers, idle timeout) are tracked in #277.

## Measured

`./gradlew check` with a warm build cache (2026-11-27, 10 cores, 12 GB):

| Case | Before | After |
|---|---|---|
| New worktree, commit already built elsewhere (the CI case) | 108 s | 6 s |
| Nothing changed (same worktree) | 3 s | 3 s |

Before: `:sharedUI:jvmTest` (91 s) and `:sharedLogic:jvmTest` (55 s) always ran, because multiplatform test tasks were kept out of the cache. [ADR 0016](adr/0016-ci-pipeline.md) caches them.

To see where time goes: `./gradlew <tasks> --profile` writes `build/reports/profile/*.html`. To see why a task missed the cache: `-Dorg.gradle.caching.debug=true`, then compare the input hashes it prints in two checkouts. Build scans (`--scan`) upload to a public service, so they are not used here.

## Settings

| Guide item | Tyba | Why |
|---|---|---|
| Recent Gradle, JDK and plugins | Gradle 9.9, JDK 25 toolchain, current AGP and Kotlin | Kept current with the catalog |
| Parallel execution | `org.gradle.parallel=true` | Modules build at the same time |
| Tooling parallelism | `org.gradle.tooling.parallel=true` | Gradle 9.4 deprecates taking it from `org.gradle.parallel` |
| Daemon | Default (on) | A CI job's Gradle calls share one daemon, which ends with the job's machine |
| Build cache | `org.gradle.caching=true`, local cache only | CI keeps the build cache in the Actions cache (`actions/cache` in `.github/actions/gradle`, [ADR 0016](adr/0016-ci-pipeline.md)): every run writes it; a pull request's entries are scoped to that pull request, so its next push starts from its own last build |
| Incremental custom tasks | The task types live in `build-logic` (`FetchArchive`, `Jmods`, `GenerateTrackerClientIds`, `ProguardJdk`, and `tyba.pitest` for PIT); the module scripts only register and configure them. `FetchArchive` (wireproxy for Android, libmpv and wireproxy for the Windows and macOS packages) and `Jmods` are `@CacheableTask`, `aboutFiles` declares its inputs and outputs | A new worktree takes downloads from the cache |
| Heap | `org.gradle.jvmargs`, `kotlin.daemon.jvmargs` | See #277 |
| No work at configuration time | `providers.exec` only for `scripts/release/changelog.sh` (a few `git` calls; `--no-tags`, so only `CHANGELOG.md`, outside packaging) | It is a configuration cache input, so it reruns on every build to check it. Cheap |
| Release version | `-PappVersion` only from the packaging scripts and `release.yml`; every other build is `0.0.0-dev` | A new tag changed the About files and every Android manifest, so it reran nearly every test and lint task; now it changes no cache key outside packaging |
| Plugins only where needed | Shared setup in `build-logic` convention plugins (ADR 0002): every base plugin applies `tyba.spotless`, and the measured modules apply `tyba.kover`; the root build holds only the Kover aggregate and `coverageRatchet`, with no `subprojects {}` or `allprojects {}` | Module build scripts read repo files through `layout.settingsDirectory`, never `rootProject`, so the build runs with Isolated Projects on (below) |
| Fixed dependency versions, few repositories | Every version in `gradle/libs.versions.toml`, no dynamic or `-SNAPSHOT` versions; Maven Central, Google (only the `com.android`, `com.google` and `androidx` groups), JitPack (only jxlatte) and the plugin portal, all declared in `settings.gradle.kts` (`FAIL_ON_PROJECT_REPOS`), so a dependency is asked of the repositories that serve its group. The Foojay resolver provisions the JDK 25 toolchain on a machine without it. `build-logic/settings.gradle.kts` sets `FAIL_ON_PROJECT_REPOS` and the same Google filter for the convention plugins' own dependencies. Resolution time is measured in [Google's Maven content filter](#googles-maven-content-filter) | Nothing to resolve again on each build |
| Test parallelism (`maxParallelForks`) | 1 (the default) | Measured for `sharedUI` and `sharedLogic`: 2 forks went from 43 s to 29–47 s (noisy), 3 forks made a timing test fail (`ControllerTest`). With caching, tests rarely run in full. A fork takes a worker lease, so 2 forks need 2 workers |
| `forkEvery` | Not set | A new JVM per batch only adds startup time here |
| Test reports off | Left on | Small cost, and CI failures need them |
| Fork `javac` | No Java sources | Kotlin compiles in the Kotlin daemon |
| Isolated Projects | `org.gradle.isolated-projects=true` | A build script that reaches into another project fails the build; Gradle configures projects in parallel on a configuration cache miss. Incubating; accepted while the app is in alpha |

## Isolated Projects

`gradle.properties` turns it on for every build, local and CI. A build script, convention plugin or plugin that reads or changes another project's state (`rootProject.file`, `project(":x").version`, `subprojects {}`) fails the build with "Project ':a' cannot access ... on another project ':b'"; read repo files through `layout.settingsDirectory` or `isolated.rootProject.projectDirectory` instead.

On a configuration cache miss, [Gradle 9.9.1 configures all projects in parallel](https://docs.gradle.org/9.9.1/userguide/isolated_projects.html#current_limitations). The `configure` job in `ci.yml` runs `./gradlew --dry-run check coverageRatchet` on every pull request and push, even when `affected.sh` selects no tasks. The dry run configures the full `check` task graph and skips its task actions. Violations in lazy task configuration can surface when Gradle adds those tasks to the graph. These graphs configure with no problem (`--dry-run`, 2026-12-13, Gradle 9.9.1): `spotlessCheck`, `detektChecks`, `check coverageRatchet -x detektChecks -x lint`, `lint`, `koverXmlReport`, a single module's `check`, `assemble`; the nightly's `:sharedLogic:jvmTest -Pfuzz`, `:sharedLogic:pitest`, `:androidApp:assembleRelease` and `:desktopApp:proguardReleaseJars`; the release and packaging `:androidApp:releaseApks`, `:desktopApp:createDistributable`, `:desktopApp:createReleaseDistributable` and `:desktopApp:packageReleaseDistributionForCurrentOS`; `:androidApp:generateBaselineProfile`, `:baselineprofile:pixel6Api34BenchmarkReleaseAndroidTest` and `:desktopApp:hotRun`. None needed a fix.

What cannot comply: GitHub's dependency graph plugin (the `dependency-submission` job). Its `ForceDependencyResolutionPlugin` makes a root task depend on every subproject's (gradle/github-dependency-graph-gradle-plugin#109, open), so that job passes `-Dorg.gradle.isolated-projects=false`. It only reads the dependency graph and is outside the gate. Compose Multiplatform's Windows MSI packaging (the Windows job of `.github/workflows/desktop.yml`): its `WixToolset.kt` (Compose 1.12.2) registers the `downloadWix` and `unzipWix` tasks in the root project and reads the root project's `layout.buildDirectory` while `:desktopApp` configures, so that job passes `-Dorg.gradle.isolated-projects=false`. It builds the release MSI only and is outside the gate.

Measured with `./gradlew --no-daemon --profile check coverageRatchet --dry-run` and no configuration cache entry (a configuration of every project), 10 cores, 12 GB, build-logic already compiled; peak memory is the largest resident set of the Gradle processes (`/usr/bin/time`):

| | Configuration (Gradle's build time) | Peak memory |
|---|---|---|
| Off | 16 s, 14 s, 14 s | 739 MB, 695 MB, 754 MB |
| On | 12 s, 12 s, 12 s | 830 MB, 732 MB, 846 MB |

Parallel configuration saves about 2 s per configuration and costs up to about 100 MB more at peak, well inside the 2 GB daemon heap.

## Google's Maven content filter

The `google()` filter in `settings.gradle.kts` and `build-logic/settings.gradle.kts` allows `com\.android.*`, `com\.google.*` and `androidx.*`. Checked on 2026-12-13 (a point-in-time result, not a check in the tree) by resolving every resolvable configuration (and each build script classpath) of the root build's nine modules and of `build-logic`, with an init script that registers a task in `allprojects` and resolves `project.configurations` and `project.buildscript.configurations`; repeat it with `./gradlew -I <init script> <task> --continue` in the root and with `-p build-logic`: every group that resolved either matches the filter (the `androidx.*`, `com.android.*`, `com.google.*` groups of the Android Gradle plugin, AndroidX, Media3, Room, KSP, Guava, Truth, ZXing and the rest) or comes from Maven Central, JitPack or the plugin portal (`org.jetbrains.*`, `io.*`, `org.apache.*`, `com.squareup.*`, `com.github.Traneptora` and so on). `org.jetbrains.androidx.*` is JetBrains' fork on Maven Central, so the filter correctly leaves it out of Google. No group needed a wider filter.

A group served only by Google that the filter excludes makes resolution fail with "could not find", so the check is resolution itself and there is no separate task. The `tests`, `lint` and `static` jobs resolve the configurations their tasks use on every pull request; the `dependency-submission` job (pushes to `dev` and `master` only) resolves every configuration of every project, so it is the job that would show one no task uses (it is not part of the required `check`). The Windows and macOS packages resolve `compose.desktop.currentOs` for their own OS on their own runner (`.github/workflows/desktop.yml`); it pulls `org.jetbrains.skiko`, which is on Maven Central.

Measured on 2026-12-13 (Gradle 9.9.1, 10 cores, 12 GB, one network): a cold resolution through `tyba-gradle` with `--no-daemon --no-build-cache --profile :sharedLogic:dependencies`, each run with a fresh throwaway `GRADLE_USER_HOME` (empty dependency and plugin cache, so every plugin, build-logic and `sharedLogic` artifact is downloaded; only the Gradle distribution and the JDK toolchain were linked in), the configuration cache entries removed, and the filters (the three `google()` blocks and the JitPack `includeModule`) taken out of both settings files for the "without" runs, never committed. Three runs each, alternating, in the profile report's "Dependency Resolution" total (the time spent resolving every configuration of the build, including its downloads) and "Total Build Time":

| | Filters | Dependency resolution | Total build time |
|---|---|---|---|
| Run 1 | with | 67.3 s | 237 s |
| Run 2 | with | 63.0 s | 199 s |
| Run 3 | with | 66.0 s | 212 s |
| **Median** | **with** | **66.0 s** | **212 s** |
| Run 1 | without | 104.7 s | 240 s |
| Run 2 | without | 93.5 s | 233 s |
| Run 3 | without | 95.7 s | 232 s |
| **Median** | **without** | **95.7 s** | **232 s** |

The filters cut cold resolution by about 30 s (30 %) and the build by about 20 s: without them, Gradle asks Google's repository (and JitPack) for every module that Maven Central serves, and the misses cost a request each. A warm cache resolves nothing again, so a build that already has its dependencies does not see this; it matters for a new machine, a cleared cache and a CI job that starts without a Gradle home, where Maven Central answered the extra requests with HTTP 429.

A dependency from a Google group outside the three patterns (an `android.arch` artifact, say) needs the filter widened in both settings files.

## Compose Hot Reload

`desktopApp` applies `org.jetbrains.compose.hot-reload` without a version of its own: the Compose Gradle plugin on the root classpath brings it (1.2.0 with Compose 1.12.2), so a `compose` bump moves both. It adds only the `hot*` and `reload` tasks and changes nothing in `run`, packaging or the Flatpak. It configures with the configuration cache on (`./gradlew :desktopApp:tasks --all` lists `hotRun`).

## Tasks that run every time

They are cheap (under 1 s together) and come from plugins: `kmpPartiallyResolvedDependenciesChecker`, `check*ComposeLibrariesCompatibility`, the `spotless*Check` tasks (they read every Kotlin file) and `koverVerify`.

## CI

The `ci` workflow runs on GitHub's `ubuntu-24.04` runners (4 cores, 16 GB each), with the settings of `gradle.properties` ([ADR 0017](adr/0017-github-forge.md)), as six jobs ([ADR 0016](adr/0016-ci-pipeline.md)):

- `checks` runs the commit lint, gitleaks, the doc check and the self-tests of `affected.sh` and `nightly.sh`, then `affected.sh`. On a pull request the doc check and the self-tests pass at once when it changes nothing they read ([ADR 0016](adr/0016-ci-pipeline.md)).
- `configure` configures every project under Isolated Projects (`--dry-run`, skips the selected task actions) beside `checks`, on every run.
- `static` (spotless, then detekt), `tests` (`check coverageRatchet` without detekt and Android lint) and `lint` (Android lint) then run side by side, each with its own Gradle setup and cache entries. `affected.sh` picks each job's tasks from the changed files: none for a change Gradle does not read, every module for a global file, only `coverageRatchet` for the coverage floors and only `detektChecks` for the detekt config, and otherwise the touched modules, their dependents and `:architecture` (`:testing` runs only when it or something it depends on changes) ([ADR 0016](adr/0016-ci-pipeline.md)). A job with no tasks is skipped.
- `check`, the one check branch protection requires, passes when every other job passed or was skipped.

A push to `dev` or `master` runs every module and fills the Gradle cache a new pull request starts from; each pull request then writes its own entries, which only its later pushes restore. A newer push to a pull request cancels its running jobs (`concurrency` in `ci.yml`). Each Gradle job pays its own setup (about 40 s: the JDK, the Android SDK and Gradle from the cache, then configuration) and compiles what its tasks need, so the three jobs compile `sharedLogic` and `sharedUI` each; the wall time is the longest job instead of the sum.

### CI details

- Branch protection on `dev` and `master` requires the `check` job. A newer push to a pull request cancels its running jobs; a push to `dev` or `master` runs to the end, since the release waits for `master`'s run.
- `checks` lints the pull request's commits (Conventional Commits, `scripts/check/test-commits.sh`) and scans them with gitleaks (pinned version and hash); on a push gitleaks scans the whole history. `tests` installs the X11 and OpenGL libraries the desktop tests need when the image lacks them. Failed jobs upload their reports and screenshot diffs.
- `dependency-submission` runs on pushes only, outside the gate, without a cache.
- A file Gradle does not read (docs, most of `scripts/`, `packaging/`, `.claude/`, the nightly and release workflows) runs no Gradle. A root build file, `gradle/`, `build-logic/`, the rest of `config/`, `ci.yml` and `scripts/ci/` run everything. `coverageRatchet` reads every measured module, because Kover's merged report credits classes with every module's tests; unaffected modules come from the build cache.
- `.github/actions/gradle` installs the pinned Temurin JDK (`scripts/ci/jdk.sh`; the Foojay resolver is not used there: neither it nor `actions/setup-java` can name a respin such as 25.0.5.1+2, and jlink refuses jmods of another build), Gradle (`setup-gradle` with the basic provider and its cache disabled, so no proprietary cache code runs) and the pinned Android SDK (`scripts/ci/android-sdk.sh`). `actions/cache` keeps two entries per job: the Gradle home, keyed by the build files' hash, restored by every run from the job's newest entry on the same branch, then the base branch, but saved (`.github/actions/gradle-save`) only by a push to `dev` or `master` and by the nightly's Gradle jobs (a release builds without the cache); and the build cache with the configuration cache and `build-logic`'s execution history, saved every run and restored the same way. The restored configuration cache entry is kept only when the Gradle home's key matched exactly: it needs the build scripts compiled into that home, and a pull request that changes a build script compiles it into a home no run of its saves, so a restore-key match loaded the entry without them ("Class ... not found in class loader ... project-sharedUI(export)").
- The shared Gradle action configures 8 total attempts for transient repository failures such as HTTP 429, with exponential backoff starting at 2 s in the CI Gradle user home.
- Test tasks are cacheable (`kotlin.tests.individualTaskReports=true`, so a failing test fails its own task and a failure is never stored).
- The caches share the repository's 10 GB and GitHub evicts the least recently used; a Gradle home is 1 to 4 GB per job and a new one is saved whenever a build file changes, so on 2026-12-13 the repository held 12.44 GB in 18 entries (dev: tests 3.90 GB, lint 3.22 GB, static 1.12 GB, configure 1.11 GB, several superseded per job). Over the limit GitHub evicted dev's entries, the next jobs started cold and met Maven Central's HTTP 429 (#771). So only pushes to `dev` and `master` save a Gradle home (pull requests restore dev's), and `gradle-save` deletes the job's `gradle-home-<job>-*` entries on that ref created before the new one, only after the listing shows the new one saved and best-effort (a failed delete is a warning), so parallel runs never remove the newest (its jobs hold `actions: write`; the restore prefix already carried their content forward): one entry per job, about 7.4 GB for the four with the build caches. A scheduled workflow stops after 60 days without repository activity. The nightly keeps its state (`scripts/ci/nightly.sh`) and the fuzz corpus in the Actions cache; PIT runs the changed groups, the one tried longest ago first.
- Workflows pin every action by commit SHA, keep a read-only token except where a job uploads, and check out without credentials.

### Forge and releases

GitHub holds code, issues, pull requests, CI and releases; there is no mirror, and the extension repositories stay where they are. `.github/workflows/release.yml` runs on a `v*` tag from `scripts/release/tag.sh` (feat minor, fix and perf patch, breaking major, `-alpha.N` while the channel is alpha; an annotated tag on `master`). It checks the tag name and that the commit is on `master`, waits for `ci.yml` to pass on that commit, builds the signed APKs in one job, the Windows MSI and the macOS DMGs through `.github/workflows/desktop.yml` (one job each on `windows-2025`, `macos-15` and `macos-15-intel`, then one upload job) and the Flatpak bundles (x64 and arm64, one job each on its own runner, the same multi-arch Fedora image) in privileged containers in two more; the uploading jobs use distinct file names, so `github.sh` needs no lock, and attaches the files to the GitHub release with `scripts/release/github.sh` (pre-release for alpha and beta). Release builds use no caches, and releases are not pruned. The reviewer posts a comment review with `gh` whose first line is the verdict, because GitHub refuses an approval on one's own pull request. `tyba-gradle` queues local Gradle runs (a lock and a 20-minute timeout), since parallel agents share the machine's memory; `scripts/dev/setup.sh` checks that `gh` is logged in, enables the hooks and installs it.

### Dependency floors

`gradle/dependency-floors.txt` lists, one `group:name:version` per line, the lowest version Gradle may resolve for a transitive module that has a security advisory, with a comment naming who brings it (the Android Gradle Plugin: Bouncy Castle, Guava, Wire, jose4j, JDOM; Android lint: commons-lang3, HttpClient; Kover's reporter: FreeMarker; Roborazzi's Truth: Guava). Each line is a dependency constraint (a `require`, not `strictly`) whose `because` is the last comment line above it, so `dependencyInsight` shows the advisory. The convention plugins (`build-logic/convention/src/main/kotlin/DependencyFloors.kt`, called from `tyba.kmp`, `tyba.jvm`, `tyba.android.application` and `tyba.android.test`) put the constraints in a `dependencyFloors` bucket that each resolvable configuration extends when it first resolves (`withDependencies`), once its roles are final: plugins create classpaths (lint, Kover, detekt) that do not extend `implementation`, AGP replaces its variant classpaths' parents, and a bucket under `implementation` would also reach the consumable `apiElements` and `runtimeElements`, which would publish the floors (only `androidApp`'s variant `RuntimeElements` carry them, as AGP makes them extend the runtime classpath). The plugins themselves are on the root project's build script classpath, which the root `build.gradle.kts` raises with the same constraints in its `buildscript` block (a copy of the parser, since that block cannot call `build-logic`; `DependencyFloorsParityTest` in `build-logic` runs the copy and `parseDependencyFloors` on the same files and fails when they differ); no newer Android Gradle Plugin, lint or Kover drops these versions yet. The root project's own configurations get no floors, since it applies no convention plugin: its only classpaths are Kover's, which hold none of the flagged modules. A constraint only raises a module the graph already holds, and conflict resolution keeps the higher version: a request for Guava below 33.7.2 resolves to `33.7.2-jre`, one above keeps its own, and Guava's Gradle metadata gives Android builds the Android variant either way. A line goes once nothing asks for less than it.

### Where the time goes

From the CI logs of the local Forgejo runner this repository used before ADR 0017 (2026-11-30, one worker, the build cache on the runner's volume):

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

A CI job checks out anew, so its first Gradle call configures ("no cached configuration is available", 2 to 7 s); the job's calls run different task sets, so each one configured. `setup-gradle` never carried the configuration cache between runs, even with the `GRADLE_ENCRYPTION_KEY` secret of [ADR 0016](adr/0016-ci-pipeline.md) (#554); `actions/cache` now keeps the project's `.gradle/configuration-cache` and `build-logic/convention/build` with its execution history (`build-logic/.gradle/<version>/executionHistory`), encrypted with that key ([ADR 0016](adr/0016-ci-pipeline.md)). Spotless's default line endings had made every configuration read `.git/HEAD` (through JGit), so a new commit invalidated the entry; it now writes LF.

The doc check (1.6 s), `affected-test.sh` (3.5 s) and `nightly-test.sh` (0.5 s) ran in every job on the local runner, about 5 s of each cached job; on a pull request they now pass at once unless it changes a file they read.

The spotless call runs before detekt so a formatting finding fails in seconds rather than after the compiles detekt's type resolution needs. Of the 22 failed runs from 760 to 885 whose log names a failing task, one (820) failed on spotless; the rest failed on detekt findings, tests, Android lint or the coverage ratchet. The extra call costs about a second.

### detekt's compiler errors

The type-resolved detekt tasks logged "There were N compiler errors found during analysis" (85 for `:sharedLogic:detektMainJvm`, 66 for `:sharedUI:detektMainJvm`). The classpath is complete; with `debug = true` the errors are:

- 45 `unresolved reference 'serializer'` and the 34 type-inference errors that follow from them: detekt 2.0 (alpha.6 and alpha.7) loads no compiler plugin, so kotlinx.serialization's generated members never resolve, and `-Xplugin` in `freeCompilerArgs` is ignored (detekt#7531, open).
- `expect and corresponding actual are declared in the same module`: detekt analyses `commonMain` and the platform source set as one module. The generated `actual`s (KSP's Room constructor, the Compose resource accessors) are now left out of detekt's sources, which takes 85 to 81 and 66 to 51; the hand-written `expect`/`actual` pairs remain.

Rules that need a resolved type skip the expressions these errors touch; the rest report as before.

### Nightly

The nightly (`.github/workflows/nightly.yml`) runs its jobs side by side: `fuzz` every night, `release-builds` and `pitest` only when `dev` changed the modules they cover since they last passed ([ADR 0016](adr/0016-ci-pipeline.md), [ADR 0017](adr/0017-github-forge.md)). From the job logs of the local runner (2026-11-30):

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
