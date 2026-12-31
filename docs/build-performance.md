# Build performance

What the build does with each recommendation of Gradle's [performance guide](https://docs.gradle.org/current/userguide/performance.html), and why. Memory settings are under [Memory](#memory).

## Incremental build scenarios

`config/gradle-profiler/build.scenarios` holds the Gradle Profiler scenarios of the feature-module evaluation (#1015), run on `ubuntu-24.04`:

| Scenarios | Change | Tasks |
|---|---|---|
| `ui_abi`, `ui_non_abi` | ABI or non-ABI edit in `app/feature/reader/src/commonMain/kotlin/reader/CropBorders.kt` | `:app:sharedUI:compileKotlinJvm` |
| `ui_android_abi`, `ui_android_non_abi` | the same edits | `:app:sharedUI:compileAndroidMain` |
| `core_abi`, `core_non_abi` | ABI or non-ABI edit in `app/ui-core/src/commonMain/kotlin/core/BrowsePlace.kt` | `:app:sharedUI:compileKotlinJvm` |
| `shell_abi`, `shell_non_abi` | ABI or non-ABI edit in `app/sharedUI/src/commonMain/kotlin/browse/BrowseWhere.kt` | `:app:sharedUI:compileKotlinJvm` |
| `logic_abi`, `logic_non_abi` | ABI or non-ABI edit in `core/sharedLogic/src/commonMain/kotlin/history/WatchStatsReport.kt` | `:core:sharedLogic:compileKotlinJvm`, `:app:desktopApp:compileKotlin` |
| `logic_android_abi`, `logic_android_non_abi` | the same edits | `:core:sharedLogic:compileAndroidMain` |
| `journey_config` | none: configuration time of a dry run that reuses the configuration cache | `:app:desktopApp:journey --dry-run` |
| `clean_ui` | none: clean compile without the build cache | `clean`, then `:app:sharedUI:compileKotlinJvm` |

Run it with `gh workflow run build-perf.yml --ref <branch>`, optionally `-f scenarios="ui_abi logic_abi"`. A run that includes a journey scenario also runs the journey's dry run twice with two different requests, as `journey.sh` writes per run (`build/verify/journey-request.properties`; `-P` values would key the configuration cache), and says in the summary whether the second reused the configuration cache. The step summary lists each scenario's mean and median, and the `build-perf` artifact holds `profile-out/` (CSV, HTML, JSON and log) and the Kotlin build reports (`build/reports/kotlin-build/`), which say per compilation whether it ran incrementally and why not.

## CI benchmark

Two CI runs of different pull requests build different trees, so they do not say what a change to the CI did. `sh scripts/dev/benchmark.sh run` measures the jobs of `.github/workflows/ci.yml` on fixed commits, for the `.github` and `scripts/ci` of the pushed branch (`--ref`), and prints wall time, runner minutes, time per job, cache misses and tasks from the build cache:

| Case | Commit against base | Gate |
|---|---|---|
| `small` | `55a5581b` against `50a91245`, a fix | light |
| `large` | `534bc396` against `01a9455e`, a feature | light |
| `full` | `413ee4ad` against `954d6299`, a milestone into `dev` | full |

- `.github/workflows/benchmark.yml` calls `ci.yml`, so nothing is copied, and its jobs report as `gate / ...`, never as the required `check`. `scripts/ci/fixed-commit.sh` puts the fixed commit under the branch's own CI files. A change outside `.github` and `scripts/ci` (`gradle.properties`, `build-logic`) is not measured. The three commits are from before `iosApp`, so the `ios` job has nothing to do there and is not measured either.
- Cold restores no cache. Warm restores what a new branch gets, the caches of `dev` at that moment: compare warm runs only when "Caches of dev at" names the same commit in both (the script warns when it differs). A change to `.github/actions/gradle/action.yml` or to a build file also changes the cache keys.
- Warm `full` is the floor: its tree was the tip of `dev` when the baseline ran, so everything it needs was cached. Cold is the ceiling. A real gate lies between, so a change to the caches (#1544, #1545) is judged by the usual runs on `dev` and on a milestone's branch (`timings.py` of `.agents/skills/ci-optimization`), not by warm `full`.
- Wall time is the longest chain of jobs that need each other, as if none waited for a runner; the rest of the run's time has its own column. `timings.py` counts the wait in, so its wall times do not compare with these.
- A run saves no cache: it is started by hand, and `gradle-save` saves and deletes only on a push or a pull request (`scripts/ci/fixed-commit-test.sh` checks that). It leaves out the checks on a pull request's own commits and description, which take seconds.
- `.agents/skills/ci-optimization/scripts/benchmark.py` runs finished runs again, with the CI they had. Use it for a workflow this one does not call (packages, release, nightly), and `benchmark.sh` to compare the CI of two branches on the same code.
- Compare medians of three or more runs each, taken with the same script; a difference smaller than the spread is no result. `sh scripts/dev/benchmark.sh table <run id>...` prints the tables again.
- GitHub dispatches only a workflow it knows: one on the default branch, or one that has run before.

## Incremental compilation in the shared modules

The Kotlin build reports of `build-perf` (#1241) show why a non-ABI edit in a `commonMain` file of `sharedUI` or `sharedLogic` costs as much as an ABI one (an edit only in `jvmMain` or `androidMain` stays incremental): every such compilation ends in "Non-incremental compilation will be performed: Incremental compilation might be incorrect (KT-62686)". The incremental runner of Kotlin 2.4 and 2.5 (`IncrementalCompilerRunner`) throws `RequireRebuildForCorrectnessInKMPException` and rebuilds the whole compilation when the dirty set touches a non-leaf fragment, which in a multiplatform compilation is any `commonMain` (or `jvmSharedMain`) file; the safe path for a common edit is a full rebuild, and the only switch off it is the plugin's internal unsafe multiplatform option (`enableUnsafeIncrementalCompilationForMultiplatform` in the runner), which brings back the stale-resolution bug KT-62686 fixed (Kotlin 2.5 has an experimental safe one, `kotlin.jvm.enableIncrementalCompilationOfCommonSources`, which the build does not use). So the cost of an edit in shared code is the size of its module's compilation (`:app:sharedUI:compileKotlinJvm` about 33 s of compiler time on CI, `:core:sharedLogic:compileKotlinJvm` about 20 s), which is what Gradle feature modules reduce.

## Feature modules

Medians of `build-perf` on `ubuntu-24.04` with Kotlin 2.4.21, before the split (run 50154854331, one `sharedUI`) and after `ui-core` and `feature/reader` (run 50198754213):

| Scenario | One `sharedUI` | Split |
|---|---|---|
| `ui_abi`, `ui_non_abi` (reader edit) | 40.8 s, 40.2 s | 6.7 s, 7.7 s |
| `ui_android_abi`, `ui_android_non_abi` | 38.9 s, 39.7 s | 6.5 s, 8.6 s |
| `core_abi`, `core_non_abi` (`ui-core` edit) | not measured (one module, as `ui_*`) | 11.9 s, 11.6 s |
| `shell_abi`, `shell_non_abi` (edit in a feature left in `sharedUI`) | not measured (one module, as `ui_*`) | 24.0 s, 24.0 s |
| `clean_ui` | 75.1 s | 65.6 s |
| `logic_*` (`sharedLogic` edit, unchanged) | 25.3 s to 27.7 s | 21.9 s to 26.4 s |

An edit rebuilds its own module whole (see above); a module that depends on it stays incremental while the change reaches none of its own sources, which is why an ABI edit in `ui-core` that `sharedUI` does not call costs 12 s. With `feature/player` out too (run 50284941417), an edit in the shell costs 21.3 s (`shell_abi`) and 22.4 s (`shell_non_abi`); with `feature/subscriptions` out as well (run 50295364681), 19.5 s and 20.4 s, against 21.6 s and 22.3 s for the shell with only `feature/player` out measured in the same hour (run 50295371253). Runs of the same code vary by a few seconds (another run of it gave 24.3 s and 26.0 s), so compare runs made together. With Settings in `feature/settings` (run 50305543674), the shell medians are 12.9 s (`shell_abi`) and 14.3 s (`shell_non_abi`). `sharedLogic` stays one module: every domain shares one Room `TybaDatabase` ([ADR 0002](adr/0002-module-layout-and-di.md)).

A package of `sharedUI` deserves its own module when both hold, and the owner decides:

- An edit in the shell costs over 15 s (the `shell_abi` and `shell_non_abi` medians of `build-perf`).
- The package imports nothing else from `sharedUI` or from another feature module (`ui-core` and its resources are fine).

`sh scripts/dev/feature-modules.sh`, run by the `kotlin-standards` audit, lists each package's size, the commits that touched it in the last 90 days and the imports that keep it in `sharedUI`; among packages that can move, the larger and more often changed ones save the most. It only reports: it never fails a build.

## Measured

`./gradlew check` with a warm build cache (2026-11-27, 10 cores, 12 GB):

| Case | Before | After |
|---|---|---|
| New worktree, commit already built elsewhere (the CI case) | 108 s | 6 s |
| Nothing changed (same worktree) | 3 s | 3 s |

Before: `:app:sharedUI:jvmTest` (91 s) and `:core:sharedLogic:jvmTest` (55 s) always ran, because multiplatform test tasks were kept out of the cache. [ADR 0016](adr/0016-ci-pipeline.md) caches them.

To see where time goes: `./gradlew <tasks> --profile` writes `build/reports/profile/*.html`. To see why a task missed the cache: `-Dorg.gradle.caching.debug=true`, then compare the input hashes it prints in two checkouts. Build scans (`--scan`) upload to a public service, so they are not used here.

About files generated in the build directory have no `--profile` before/after measurement recorded; `AboutFiles` and `AboutComposeResources` are `@CacheableTask`, so a new worktree restores them from the build cache.

## Settings

| Guide item | Tyba | Why |
|---|---|---|
| Recent Gradle, JDK and plugins | The Gradle of `gradle/wrapper/gradle-wrapper.properties` (9.9.4), JDK 25 toolchain, current AGP and Kotlin | Kept current with the catalog |
| Parallel execution | `org.gradle.parallel=true` | Modules build at the same time |
| Tooling parallelism | `org.gradle.tooling.parallel=true` | Gradle 9.4 deprecates taking it from `org.gradle.parallel` |
| Daemon | Default (on) | A CI job's Gradle calls share one daemon, which ends with the job's machine |
| Daemon JVM | `gradle/gradle-daemon-jvm.properties` asks for Java 25 | The daemon's options in `gradle.properties` (`-XX:+UseCompactObjectHeaders`) stop an older JVM from starting, so a machine whose default `java` is older still builds: Gradle picks an installed JDK 25, or downloads one through Foojay. After a change of `jdk` in the catalog run `./gradlew updateDaemonJvm` |
| Build cache | `org.gradle.caching=true`, local cache only | CI keeps the build cache in the Actions cache (`actions/cache` in `.github/actions/gradle`, [ADR 0016](adr/0016-ci-pipeline.md)): a push to `dev` and a pull request write it ([who writes what](#caches)); a pull request's entries are scoped to that pull request, so its next push starts from its own last build |
| Incremental custom tasks | The task types live in `build-logic` (`FetchArchive`, `Jmods`, `ProguardJdk`, `AboutFiles`, `AboutComposeResources`, `CoverageRatchet` with the `tyba.coverage.ratchet` plugin, `registerReleaseApks`, and `tyba.pitest` for PIT); the module scripts only register and configure them. `FetchArchive` (wireproxy for Android, libmpv and wireproxy for the Windows and macOS packages), `Jmods`, `AboutFiles` and `AboutComposeResources` are `@CacheableTask` | A new worktree takes downloads or generated files from the build cache |
| Heap | `org.gradle.jvmargs`, `kotlin.daemon.jvmargs` | See [Memory](#memory) |
| No work at configuration time | `providers.exec` only for `scripts/release/changelog.sh` (a few `git` calls; `--no-tags`, so only `CHANGELOG.md`, outside packaging) | It is a configuration cache input, so it reruns on every build to check it. Cheap |
| Release version | `-PappVersion` only from the packaging scripts and `release.yml`; every other build is `0.0.0-dev` | A new tag changed the About files and every Android manifest, so it reran nearly every test and lint task; now it changes no cache key outside packaging |
| Plugins only where needed | Shared setup in `build-logic` convention plugins (ADR 0002): every base plugin applies `tyba.spotless`, and the measured modules apply `tyba.kover`; the root build holds only the Kover aggregate and `coverageRatchet`, with no `subprojects {}` or `allprojects {}` | Module build scripts read repo files through `layout.settingsDirectory`, never `rootProject`, so the build runs with Isolated Projects on (below) |
| Fixed dependency versions, few repositories | Every version in `gradle/libs.versions.toml`, no dynamic or `-SNAPSHOT` versions; Maven Central, Google (only the `com.android`, `com.google` and `androidx` groups), JitPack (only jxlatte, as its exclusive content, so Maven Central is never asked for it) and the plugin portal, all declared in `settings.gradle.kts` (`FAIL_ON_PROJECT_REPOS`), so a dependency is asked of the repositories that serve its group. The Foojay resolver provisions the JDK 25 toolchain on a machine without it. `build-logic/settings.gradle.kts` sets `FAIL_ON_PROJECT_REPOS` and the same Google filter for the convention plugins' own dependencies. Resolution time is measured in [Google's Maven content filter](#googles-maven-content-filter) | Nothing to resolve again on each build; every artifact is checked against `gradle/verification-metadata.xml` ([Dependency verification](#dependency-verification)) |
| Test parallelism (`maxParallelForks`) | 1 (the default) | Measured for `sharedUI` and `sharedLogic`: 2 forks went from 43 s to 29–47 s (noisy), 3 forks made a timing test fail (`ControllerTest`). With caching, tests rarely run in full. A fork takes a worker lease, so 2 forks need 2 workers |
| `forkEvery` | 120 classes for `jvmTest` and `testAndroidHostTest` of `sharedUI`; 1 for the fuzz tests of `sharedLogic` with `-Pfuzz` | One JVM for all the screen tests grew past what a CI runner has. A new one per batch frees what the last left behind and costs two to four minutes per task. Jazzer runs one fuzz test per JVM |
| Test reports off | Left on | Small cost, and CI failures need them |
| Fork `javac` | No Java sources | Kotlin compiles in the Kotlin daemon |
| Isolated Projects | `org.gradle.isolated-projects=true` | A build script that reaches into another project fails the build; Gradle configures projects in parallel on a configuration cache miss. Incubating; accepted while the app is in alpha |

## Isolated Projects

`gradle.properties` turns it on for every build, local and CI. A build script, convention plugin or plugin that reads or changes another project's state (`rootProject.file`, `project(":x").version`, `subprojects {}`) fails the build with "Project ':a' cannot access ... on another project ':b'"; read repo files through `layout.settingsDirectory` instead.

On a configuration cache miss, [Gradle 9.9.4 configures all projects in parallel](https://docs.gradle.org/9.9.4/userguide/isolated_projects.html#current_limitations). The `configure` job in `ci.yml` runs `./gradlew --dry-run check coverageRatchet` on pushes and pull requests for which `affected.sh` selects Gradle tasks. The dry run configures the full `check` task graph and skips its task actions. Violations in lazy task configuration can surface when Gradle adds those tasks to the graph. These graphs configure with no problem (`--dry-run`, 2026-12-13, Gradle 9.9.1): `spotlessCheck`, `detektChecks`, `check coverageRatchet -x detektChecks -x lint`, `lint`, `koverXmlReport`, a single module's `check`, `assemble`; the nightly's `:core:sharedLogic:jvmTest -Pfuzz`, `:core:sharedLogic:pitest`, `:app:androidApp:assembleRelease` and `:app:desktopApp:proguardReleaseJars`; the release and packaging `:app:androidApp:releaseApks`, `:app:desktopApp:createDistributable`, `:app:desktopApp:createReleaseDistributable` and `:app:desktopApp:packageReleaseDistributionForCurrentOS`; `:app:androidApp:generateBaselineProfile`, `:baselineprofile:pixel6Api34BenchmarkReleaseAndroidTest` and `:app:desktopApp:hotRun`. None needed a fix.

What cannot comply: GitHub's dependency graph plugin (the `dependency-submission` job). Its `ForceDependencyResolutionPlugin` makes a root task depend on every subproject's (gradle/github-dependency-graph-gradle-plugin#109, open), so that job passes `-Dorg.gradle.isolated-projects=false`. It only reads the dependency graph and is outside the gate. Compose Multiplatform's Windows MSI packaging (the Windows job of `.github/workflows/desktop.yml`): its `WixToolset.kt` (Compose 1.12.2) registers the `downloadWix` and `unzipWix` tasks in the root project and reads the root project's `layout.buildDirectory` while `:app:desktopApp` configures, so that job passes `-Dorg.gradle.isolated-projects=false`. It builds the release MSI only and is outside the gate.

Measured with `./gradlew --no-daemon --profile check coverageRatchet --dry-run` and no configuration cache entry (a configuration of every project), 10 cores, 12 GB, build-logic already compiled; peak memory is the largest resident set of the Gradle processes (`/usr/bin/time`):

| | Configuration (Gradle's build time) | Peak memory |
|---|---|---|
| Off | 16 s, 14 s, 14 s | 739 MB, 695 MB, 754 MB |
| On | 12 s, 12 s, 12 s | 830 MB, 732 MB, 846 MB |

Parallel configuration saves about 2 s per configuration and costs up to about 100 MB more at peak, well inside the 2 GB daemon heap.

## Google's Maven content filter

The `google()` filter in `settings.gradle.kts` and `build-logic/settings.gradle.kts` allows `com\.android.*`, `com\.google.*` and `androidx.*`. Checked on 2026-12-13 (a point-in-time result, not a check in the tree) by resolving every resolvable configuration (and each build script classpath) of the root build's nine modules and of `build-logic`, with an init script that registers a task in `allprojects` and resolves `project.configurations` and `project.buildscript.configurations`; repeat it with `./gradlew -I <init script> <task> --continue` in the root and with `-p build-logic`: every group that resolved either matches the filter (the `androidx.*`, `com.android.*`, `com.google.*` groups of the Android Gradle plugin, AndroidX, Media3, Room, KSP, Guava, Truth, ZXing and the rest) or comes from Maven Central, JitPack or the plugin portal (`org.jetbrains.*`, `io.*`, `org.apache.*`, `com.squareup.*`, `com.github.Traneptora` and so on). `org.jetbrains.androidx.*` is JetBrains' fork on Maven Central, so the filter correctly leaves it out of Google. No group needed a wider filter.

A group served only by Google that the filter excludes makes resolution fail with "could not find", so the check is resolution itself and there is no separate task. The `tests`, `lint` and `static` jobs resolve the configurations their tasks use on every pull request; the `dependency-submission` job (pushes to `master` only) resolves every configuration of every project, so it is the job that would show one no task uses (it is not part of the required `check`). The Windows and macOS packages resolve Compose's desktop libraries for their own OS on their own runner (`.github/workflows/desktop.yml`), `org.jetbrains.skiko` among them, which is on Maven Central.

Measured with a cold resolution through `tyba-gradle` (`--no-daemon --no-build-cache --profile :core:sharedLogic:dependencies`, Gradle 9.9.1, 10 cores, 12 GB, a fresh throwaway `GRADLE_USER_HOME` so every artifact is downloaded, the configuration cache entries removed, and the filters taken out of both settings files for the "without" case), the median of three runs each:

| Filters | Dependency resolution | Total build time |
|---|---|---|
| with | 66.0 s | 212 s |
| without | 95.7 s | 232 s |

The filters cut cold resolution by about 30 s (30 %) and the build by about 20 s: without them, Gradle asks Google's repository (and JitPack) for every module that Maven Central serves, and the misses cost a request each. A warm cache resolves nothing again, so a build that already has its dependencies does not see this; it matters for a new machine, a cleared cache and a CI job that starts without a Gradle home, where Maven Central answered the extra requests with HTTP 429.

A dependency from a Google group outside the three patterns (an `android.arch` artifact, say) needs the filter widened in both settings files.

## Dependency verification

Gradle checks every artifact it resolves against `gradle/verification-metadata.xml` in strict mode ([ADR 0022](adr/0022-dependency-verification.md)): a PGP signature by a key in `<trusted-keys>` (its public key in `gradle/verification-keyring.keys`, ASCII-armored), or else the SHA-256 listed for that artifact. A build that resolves an artifact the file does not list, or whose checksum or signature does not match, fails with "Dependency verification failed" and a report under `build/reports/dependency-verification`. Sources and Javadoc jars (the IDE's downloads) are trusted by name.

After a dependency change (a version in `gradle/libs.versions.toml`, a dependency or plugin in a `*.gradle.kts` or a convention plugin, `gradle/dependency-floors.txt`, a Gradle upgrade), run `sh scripts/dev/verification.sh` and commit both files. It runs through `tyba-gradle` with `--no-daemon` in an empty Gradle home of its own, under `build/` (it grows to a few GB, more than a tmpfs `/tmp` may hold), with `gradle.properties` copied (less any `org.gradle.dependency.verification` line, so the run fails on a bad artifact like every other build) and `wrapper/` linked from yours, and `gpg` on the `PATH`: Gradle records only what it resolves, and with a warm home it answers some requests from its caches without resolving them again (a BOM that a POM imports, such as `spring-framework-bom`), so those would be missing. Since everything, keys included, is downloaded again, it takes about 20 minutes. It starts from an empty file, so a removed or bumped version leaves no entry behind, and makes four Gradle calls, the two below without and then with `-Pios` (which adds `:app:iosApp` and the shared modules' iOS targets), all with the configuration cache and Isolated Projects off, since its init script reads other projects' state at execution:

1. `resolveAllDependencies`, registered by the init script in every project of the root build and of `build-logic`: it resolves every resolvable configuration and build script configuration (external artifacts only; AGP's `*ForLint` copies are skipped, as resolving one early fails AGP's lint model task), so every Android variant, and the test, lint, detekt, Kover, PIT and fuzz classpaths are covered. `resolveDetached` resolves what lives in no project's configuration: the ktlint Spotless loads in a detached configuration of its own, and the Kotlin/Native compiler for Apple silicon, which `.github/workflows/ios.yml` uses.
2. A dry run of what CI, the nightly and the release run (`check coverageRatchet spotlessCheck detektChecks lint koverXmlReport`, `build-logic`'s `check`, `:core:sharedLogic:pitest`, `assembleDebug`, `assembleRelease`, `releaseApks`, `proguardReleaseJars`, the distributables and `packageReleaseDistributionForCurrentOS`; with `-Pios`, `:app:iosApp`'s compile and link tasks and `detektIosChecks`): the init script reads every planned task's inputs, which resolves the detached configurations plugins create for a task (KSP's analysis API, the POM files AboutLibraries reads). In dry-run mode Gradle writes `.dryrun` files, which the script moves over the real ones.

Then it edits the result in two steps. It drops an ignored key that the other call did fetch and trust: an ignored entry wins over a trusted one, so the artifacts it signed would fail. An ignored key with another reason stays: the JetBrains key is trusted for `org.jetbrains` and ignored for `compose-gradle-plugin-1.13.0.module` alone, whose signature does not verify, and without that entry Gradle fails on the signature instead of checking the file's SHA-256. Last, it narrows the keys Gradle trusted for all of `org.apache` or `com.google`: Gradle writes a regex of the common prefix when a key signed several groups, and those two namespaces have many independent publishers, so the script replaces the regex with the groups that key signed in the run, reading each signer with `gpg` from the signatures (`.asc`) in the empty Gradle home. Arguments go to every Gradle call: when Maven Central answers HTTP 429, `-I "$PWD/scripts/ci/maven-central-mirror.init.gradle"` takes the root build's dependencies from CI's mirror, with the same signature checks; plugins still come through the plugin portal, which redirects to Central, so a throttled address may have to run it again.

Gradle trusts a signing key for the groups it signed (AndroidX, the Android tools, JetBrains with Kotlin and Compose, Square, FasterXML and others); an artifact is listed by SHA-256 when it is unsigned (older AndroidX releases on Google's Maven), when no key server has its signer's key (Gradle lists the key under `<ignored-keys>`), or when its signature does not verify (`compose-gradle-plugin-1.13.0.module`, whose published metadata differs from what was signed). Review a regenerated file's diff for new trusted keys and for a SHA-256 entry that replaces a key. A regeneration lists only the groups it sees in that run, so a group added by hand is lost.

`scripts/check/verification.sh` (the `checks` job on a pull request, and `scripts/check/fast.sh`) fails a change to the catalog, the floors, the wrapper or a dependency line of a build script that leaves `gradle/verification-metadata.xml` as it is, and names the script; a line it flags wrongly passes with a `Verification-Metadata: unchanged` trailer. Dependabot opens no version updates here (the repository has no Dependabot configuration file); a Dependabot security update or any other bot's pull request gets the file by hand: check out its branch, run the script, push. The `dependency-submission` job runs with `-Dorg.gradle.dependency.verification=lenient`, since the action applies its own plugin from the plugin portal at a version it picks; it is the only build that is not strict. An IDE sync that resolves something else (an IDE-only model) fails the same way: regenerate, or sync once with `-Dorg.gradle.dependency.verification=lenient` to see what it is.

## Compose Hot Reload

`desktopApp` applies `org.jetbrains.compose.hot-reload`, pinned as `compose-hot-reload` in `gradle/libs.versions.toml` to the 1.3.0 release that Compose 1.13.0 ships; keep the two in step on a `compose` bump. It adds only the `hot*` and `reload` tasks and changes nothing in `run`, packaging or the Flatpak. It configures with the configuration cache on (`./gradlew :app:desktopApp:tasks --all` lists `hotRun`). `scripts/dev/hot.sh` starts it through `hotRunAsync`, which returns once the window's process is up: `hotRun` would hold the lock of `tyba-gradle` while the window is open, so no reload could run, and `tyba-gradle` would kill it after 20 minutes. The script sets `TYBA_FIXTURE=1`, which makes the app, a release build too, skip its start-up work and its download queue, so the seeded rows stay as they are, and lets the window shrink to 360 px.

## Tasks that run every time

They are cheap (under 1 s together) and come from plugins: `kmpPartiallyResolvedDependenciesChecker`, `check*ComposeLibrariesCompatibility`, the `spotless*Check` tasks (they read every Kotlin file) and `koverVerify`.

## CI

The `ci` workflow runs on GitHub's `ubuntu-24.04` runners, and `static` and `tests` on `ubuntu-24.04-arm` (4 cores, 16 GB each), with the settings of `gradle.properties` ([ADR 0017](adr/0017-github-forge.md)). The jobs, what each runs and the gate are in [testing.md](testing.md) and [ADR 0016](adr/0016-ci-pipeline.md); this section keeps what the caches and timings add.

The arm64 jobs reuse no configuration cache, since the one Gradle home is saved on x64. A push to `master` runs every module; a push to `dev` skips Gradle when nothing Gradle reads changed since the previous `dev` commit and runs every module otherwise, filling the caches a new pull request starts from ([Caches](#caches)); each pull request then writes its own build-cache entries, which only its later pushes restore. A newer push to a pull request cancels its running jobs (`concurrency` in `ci.yml`), except on a milestone's pull request into `dev`, where it waits for them; a push to `dev` or `master` runs to the end, since the release waits for `master`'s run. Each Gradle job pays its own setup (about 40 s: the JDK, the Android SDK and Gradle from the cache, then configuration) and compiles what its tasks need, so the `static`, `tests`, `android-tests`, `goldens` and `lint` jobs compile `sharedLogic` and `sharedUI` each, and `ios` compiles them for iOS; the wall time is the longest job instead of the sum.

### CI details

- `.github/actions/gradle` installs the pinned Temurin JDK (`scripts/ci/jdk.sh`; the Foojay resolver is not used there: neither it nor `actions/setup-java` can name a respin such as 25.0.5.1+2, and jlink refuses jmods of another build), Gradle (`setup-gradle` with the basic provider and its cache disabled, so no proprietary cache code runs) and the pinned Android SDK (`scripts/ci/android-sdk.sh`). `actions/cache` keeps the entries under [Caches](#caches). The restored configuration cache entry is kept only when the Gradle home's key matched exactly: it needs the build scripts compiled into that home, and a pull request that changes a build script compiles it into a home no run of its saves, so a restore-key match loaded the entry without them ("Class ... not found in class loader ... project-sharedUI(export)").
- The shared Gradle action configures 8 total attempts for transient repository failures such as HTTP 429, with exponential backoff starting at 2 s in the CI Gradle user home.
- Maven Central throttles a cold runner with HTTP 429 (#803: 7 of 25 runs). On CI only, `.github/actions/gradle` copies `scripts/ci/maven-central-mirror.init.gradle` into the Gradle home's `init.d`; it puts Google's mirror of Central (`maven-central.storage-download.googleapis.com/maven2/`) first in the dependency repositories of every settings file whose repositories do not include the plugin portal, which is the root build's (a `settingsEvaluated` hook). The plugins and `build-logic`'s dependencies resolve as they do locally, plugin portal first: a plugin published to both the portal and Central can differ between them (Spotless's plugin marker POM, `compose-gradle-plugin`'s Gradle module file), and [dependency verification](#dependency-verification) holds the portal's copy. It excludes the groups only Google's Maven serves (`androidx`, `com.android`, `com.google.android`, `com.google.firebase`, `com.google.gms`, `com.google.testing.platform`); the other `com.google` groups (Guava, KSP, ZXing, protobuf) are on Central, so they go through the mirror, and Central stays the fallback. Gradle verifies what the mirror serves against `gradle/verification-metadata.xml` like any repository; it serves Central's files, so the checksums and signatures are the same. A job log with the mirror in use has no `GET` to `repo.maven.apache.org`; local builds are unchanged.
- Test tasks are cacheable (`kotlin.tests.individualTaskReports=true`, so a failing test fails its own task and a failure is never stored).
- A scheduled workflow stops after 60 days without repository activity. The nightly keeps its state (`scripts/ci/nightly.sh`) and the fuzz corpus in the Actions cache; PIT runs the changed groups, the one tried longest ago first.
- `dependency-submission` runs on pushes to `master` only (a `dev` push would resolve every configuration from Maven Central for nothing, #803), outside the gate, without a cache.

### Caches

The caches share the repository's 10 GB, and GitHub evicts the least recently used. When `dev`'s entries go, every job starts cold and meets Maven Central's HTTP 429, so every entry has one writer and holds only what a later run uses (#1544). Sizes are compressed, on commit 7bf6dfd6:

| Entry | Written by | Read by | Size |
|---|---|---|---|
| `gradle-home-<hash of the build files>` | the `gradle-home` job of `ci.yml`, on a push to `dev` whose build files have none yet (it runs the gate's tasks without the tests) | every job | 1.45 GB |
| `android-sdk-<hash>` | a push to `dev` | every job but the desktop packages | 281 MB |
| `gradle-build-<job>-<commit>` | each Gradle job but `ios`, on a push to `dev` | the job on every branch; `gradle-home` reads all but `configure`'s; `compile`, `ui-tests`, `ios`, `fuzz`, `pitest` and `build-perf` read `tests`', `release-builds` reads `android-tests`' and `record-screenshots` reads `goldens`' | 327 MB for the six: `static` 85, `android-tests` 75, `tests` 69, `lint` 66, `goldens` 29, `configure` 3 |
| `gradle-pr-<job>-<commit>` | each Gradle job of a pull request but `ios` | its next push, on top of the base's entry | into `dev`: 82 MB after an edit in `feature/settings`, 278 MB after one in `sharedLogic`; into a milestone: 28 and 84 MB for `compile` alone, before `static` and `lint` ran there |
| `gradle-config-<job>-<hash>-<commit>` | the same runs | the same job | 1 to 6 MB |

The rest (the nightly's state, the fuzz corpus) is under 10 MB. CodeQL's default setup adds its dependencies and, on every push to `dev`, an overlay-base database per language, which it never deletes; only the newest of each is read. With ten pull requests into `dev` that all change `sharedLogic`, this makes 2.1 + 3.0 = 5.1 GB, and 6.5 GB for the moment in which a new Gradle home stands beside the old one.

- **One Gradle home.** The five per-job homes held 10.3 GB of files, 2.7 GB of them distinct, and took 5.8 GB compressed. One home built from nothing in 148 s (the build caches warm) holds 2.9 GB of files; all six jobs of the gate and `compile` then ran without a download, with the build cache on and, but for `configure`, off (run 51062362782). That run passed the home between jobs as an artifact, so its restore from the cache is not measured; those of 0.99 to 1.31 GB took 9 to 28 s there. By path, compressed: `modules-2` 984 MB, `transforms` 449 MB (they compress better beside the jars they come from), `wrapper/dists` 133 MB, `generated-gradle-jars` 39 MB, `kotlin-dsl` 3 MB. It starts from nothing because a home that is restored and saved again only grows: Gradle's cleanup goes by an access journal that starts empty on each runner.
- **The build cache keeps what the run used.** `scripts/ci/build-cache.sh` deletes the entries Gradle neither read nor wrote, by their access time; nothing else took them out, and an entry once reached 1.75 GB. On `dev`'s entries this took `android-tests` from 268 to 75 MB, and a second run from what was left took the same tasks from the cache (run 51066087871). The newest outputs of `build-logic` stay whether used or not: a configuration cache hit does not run it, but the next change to a build script does. A pull request also leaves out what its base's entry holds.
- **Who saves nothing.** `master` reads `dev`'s entries, which hold the same tree. A run started by hand, the nightly's Gradle jobs and the golden recording only restore; a release restores nothing.
- **Clean-up.** `gradle-save` deletes the entries a new one replaces on the same ref, once the new one is in the list and only those created before the run, so parallel runs never remove the newest; a failed delete is a warning. On a pull request it also deletes the `gradle-build-*` entries the pull request saved on its own ref before #1544, which a restore would take for its base's; its next run builds what only they held again. `cache-cleanup.yml` deletes a pull request's entries when it closes (on the `pull_request` `closed` event: GitHub refuses `pull_request_target` at startup on public repositories by default; a fork's token is read-only, and a pull request closed with a merge conflict gets no run).
- **Watching.** The nightly's `caches` job (`scripts/ci/caches.sh`) deletes Gradle entries older than a day of closed pull requests, `master` and branches other than `dev`, and all but the newest overlay-base database of each language (`cache-cleanup.yml` does the latter too, at each closed pull request), then fails when `dev` misses an entry, the total passes 8 GB or GitHub does not answer.

### Releases

A release (`.github/workflows/release.yml`, described in [platforms.md](platforms.md)) builds without any cache, and releases are not pruned. `tyba-gradle` queues local Gradle runs (a lock and a 20-minute timeout), since parallel agents share the machine's memory (see [Memory](#memory)).

### Dependency floors

`gradle/dependency-floors.txt` lists, one `group:name:version` per line, the lowest version Gradle may resolve for a transitive module that has a security advisory, with a comment naming who brings it (the Android Gradle Plugin: Bouncy Castle, Guava, Wire, jose4j, JDOM; Android lint: commons-lang3, HttpClient; Kover's reporter: FreeMarker; Roborazzi's Truth: Guava). Each line is a dependency constraint (a `require`, not `strictly`) whose `because` is the last comment line above it, so `dependencyInsight` shows the advisory. The convention plugins (`build-logic/convention/src/main/kotlin/DependencyFloors.kt`, called from `tyba.kmp`, `tyba.jvm`, `tyba.android.application` and `tyba.android.test`) put the constraints in a `dependencyFloors` bucket that each resolvable configuration extends when it first resolves (`withDependencies`), once its roles are final: plugins create classpaths (lint, Kover, detekt) that do not extend `implementation`, AGP replaces its variant classpaths' parents, and a bucket under `implementation` would also reach the consumable `apiElements` and `runtimeElements`, which would publish the floors (only `androidApp`'s variant `RuntimeElements` carry them, as AGP makes them extend the runtime classpath). The plugins themselves are on the root project's build script classpath, which the root `build.gradle.kts` raises with the same constraints in its `buildscript` block (a copy of the parser, since that block cannot call `build-logic`; `DependencyFloorsParityTest` in `build-logic` runs the copy and `parseDependencyFloors` on the same files and fails when they differ); no newer Android Gradle Plugin, lint or Kover drops these versions yet. The root project's own configurations get no floors, since it applies no convention plugin: its only classpaths are Kover's, which hold none of the flagged modules. A constraint only raises a module the graph already holds, and conflict resolution keeps the higher version: a request for Guava below 33.7.2 resolves to `33.7.2-jre`, one above keeps its own, and Guava's Gradle metadata gives Android builds the Android variant either way. A line goes once nothing asks for less than it.

### Where the time goes

A job's time is its cache misses. Before the build cache held the test tasks, a change to `sharedLogic` and `sharedUI` sources ran `:core:sharedLogic:jvmTest` (326 s), `:app:sharedUI:jvmTest` (109 s) and `:app:sharedUI:verifyScreenshots` (65 s), plus Android lint of both (about 55 s each); with every task cached a job is about 33 s. `affected.sh` saves the tasks a change cannot affect:

| Change | Job time | Gradle tasks |
|---|---|---|
| `ci.yml`, build files, scripts (global) | 70 s | 128 static, 266 check, all cached but `:testing:jvmTest` |
| `app/desktopApp/build.gradle.kts` | 54 s | 51 static, 111 check (`:testing:jvmTest` ran, the rest from cache) |
| one doc | 9 s | none |

`./gradlew --dry-run` plans 412 tasks for `check coverageRatchet` and 204 for a `desktopApp` change (`:testing:check :app:desktopApp:check coverageRatchet`); a docs-only change plans none. `coverageRatchet` still needs every measured module's tests, which come from the cache when the change leaves them alone.

### Configuration cache and the seconds-long checks

A CI job checks out anew, so its first Gradle call configures ("no cached configuration is available", 2 to 7 s); the job's calls run different task sets, so each one configured. `setup-gradle` never carried the configuration cache between runs, even with the `GRADLE_ENCRYPTION_KEY` secret of [ADR 0016](adr/0016-ci-pipeline.md); `actions/cache` now keeps the project's `.gradle/configuration-cache` and `build-logic/convention/build` with its execution history (`build-logic/.gradle/<version>/executionHistory`), encrypted with that key ([ADR 0016](adr/0016-ci-pipeline.md)). Spotless's default line endings had made every configuration read `.git/HEAD` (through JGit), so a new commit invalidated the entry; it now writes LF.

The doc check (1.6 s), `affected-test.sh` (3.5 s) and `nightly-test.sh` (0.5 s) would cost about 5 s of each cached job, so on a pull request they pass at once unless it changes a file they read.

The spotless call runs before detekt so a formatting finding fails in seconds rather than after the compiles detekt's type resolution needs. Spotless rarely fails alone, since most failed runs fail on detekt findings, tests, Android lint or the coverage ratchet, and the extra call costs about a second.

### detekt's compiler errors

The type-resolved detekt tasks logged "There were N compiler errors found during analysis" (85 for `:core:sharedLogic:detektMainJvm`, 66 for `:app:sharedUI:detektMainJvm`). The classpath is complete; with `debug = true` the errors are:

- 45 `unresolved reference 'serializer'` and the 34 type-inference errors that follow from them: detekt 2.0 (alpha.6 to alpha.8) loads no compiler plugin, so kotlinx.serialization's generated members never resolve, and `-Xplugin` in `freeCompilerArgs` is ignored (detekt#7531, open).
- `expect and corresponding actual are declared in the same module`: detekt analyses `commonMain` and the platform source set as one module. The generated `actual`s (KSP's Room constructor, the Compose resource accessors) are now left out of detekt's sources, which takes 85 to 81 and 66 to 51; the hand-written `expect`/`actual` pairs remain.

Rules that need a resolved type skip the expressions these errors touch; the rest report as before.

### Nightly

The nightly (`.github/workflows/nightly.yml`) runs its jobs side by side: `caches` ([Caches](#caches)) and `fuzz` every night; `release-builds`, `flatpak-arm64` and `pitest` only when `dev` changed their inputs since they last passed ([ADR 0016](adr/0016-ci-pipeline.md)). `flatpak-arm64` builds the arm64 Flatpak on GitHub's arm64 runner, which the x64 `release-builds` job cannot reach. An x64 planning job checks the desktop modules and Flatpak packaging inputs first, so unchanged nights need no ARM64 runner. An x64 job records the revision only after the Flatpak passes, using the same cache format as the planning job. What each job covers is in [testing.md](testing.md#nightly); the timings that shaped it:

| Job | Time | What it spends |
|---|---|---|
| `fuzz` | about 7.5 min | only the fuzz classes fork (11 targets of 31 s each); the corpus carries over |
| `release-builds` | about 6 min | `assembleRelease` 3 min 8 s, `proguardReleaseJars` 1 min 26 s, smoke test 45 s |
| `pitest` per group | 1.5 to 14 min | `subtitle-lock-crash` 98 s, `trackers` 96 s, `player` 821 s; the packages that held `library.*` are in no group, since their run was cut off by the 40-minute budget with timed-out minions |

A package glob such as `groups.A*` also matches `AutoCategoryTest`, and a mutated test helper hangs (135 of 162 minions timed out on a local run of the former `library.A*` glob, before the code moved out of `library`); `--mutableCodePaths` therefore limits PIT to the main classes. PIT also leaves out Room's `*_Impl` and kotlinx.serialization's `$$serializer` classes, and a timeout costs 2 s plus the test time instead of 4 s.

Timeouts: `fuzz` 30 min, `release-builds` 30 min, `pitest` 50 min (a 40-minute budget plus setup).

### Memory

The CI job runs on its own 16 GB machine with the settings of `gradle.properties` (four workers, the Kotlin daemon): a full `./gradlew --no-build-cache --rerun-tasks check koverXmlReport` peaked at 7.0 GB with them (2026-11-27). On CI, `.github/actions/gradle` gives the Kotlin daemon 4 GB instead of the 3 GB of `gradle.properties`: full-module runs ran it out of heap compiling `sharedUI`. Locally, 1536 MB ran out of heap compiling `sharedUI` alone; with 3 GB, the compile tasks of a `sharedUI` change (`scripts/check/compile.sh`) took 71 s cold and 33 s after a one-file edit, at a 6.6 GB peak for both daemons (2026-12-14). Local builds share the developer's 12 GB machine with the desktop, the emulator and other agents, so `tyba-gradle` runs one at a time; two at once had the OOM killer take a Gradle daemon. The JVM of `:app:sharedUI:jvmTest` grows outside its heap with every class (6.0 GB for all of them, 2026-12-31), so a new one starts every 120 classes and peaks at 2.7 GB (#2511). A test fork holds a worker lease, so a second fork needs a second worker, which lets lint or another test JVM run beside the forks.
