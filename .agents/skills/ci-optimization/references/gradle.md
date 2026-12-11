# Gradle and Kotlin

Prefix `GRADLE-`. The settings in Gradle's own performance guide, and what they need in CI.

### GRADLE-01: Turn on the build cache, parallel execution and the configuration cache.

- Applies: gradle
- Level: must
- Source: https://docs.gradle.org/current/userguide/performance.html

`gradle.properties`: `org.gradle.caching=true`, `org.gradle.parallel=true`, `org.gradle.configuration-cache=true`. Profile first (`--scan` or `--profile`) to see whether configuration, dependency resolution or a task dominates.

### GRADLE-02: Use `uses: gradle/actions/setup-gradle`, with pull requests reading the cache only.

- Applies: gradle, github
- Level: must
- Source: https://github.com/gradle/actions/blob/main/docs/setup-gradle.md

It caches the Gradle user home (dependencies, wrapper, build cache) and prunes it. By default it writes only from the default branch; when the integration branch is another (`dev`), set `cache-read-only: ${{ github.ref != 'refs/heads/dev' }}` (CACHE-01). Don't cache `~/.gradle` by hand beside it.

### GRADLE-03: Keep the configuration cache between CI runs.

- Applies: gradle, github
- Level: should
- Source: https://docs.gradle.org/current/userguide/configuration_cache.html

`setup-gradle` saves configuration-cache entries only with an encryption key: a `GRADLE_ENCRYPTION_KEY` secret passed as `cache-encryption-key`. Without it every run configures from scratch.
**Pitfall:** an input that changes on every commit (the git HEAD, a version from `git describe`, a timestamp) read at configuration time invalidates the entry: pass such values only to the tasks that package.

### GRADLE-04: Make test tasks cacheable and their inputs stable.

- Applies: gradle
- Level: should
- Source: https://docs.gradle.org/current/userguide/build_cache.html

A test task whose inputs did not change comes from the build cache; that is what lets an affected-modules run (WF-04) still produce merged reports. Keep a version, a date or the git state out of every task's inputs.
**Pitfall:** Kotlin Multiplatform aggregates test results across targets; `kotlin.tests.individualTaskReports=true` makes each test task fail on its own, so a failed run is never cached as a pass.

### GRADLE-05: Size the daemons for the runner and keep one Gradle invocation per job where you can.

- Applies: gradle
- Level: should
- Source: https://docs.gradle.org/current/userguide/performance.html

`org.gradle.jvmargs` and `kotlin.daemon.jvmargs` sized so the Gradle daemon, the Kotlin daemon and test forks fit in the runner's memory; `org.gradle.workers.max` = cores. Several `./gradlew` calls in one job reuse the daemon; a separate job per task repeats JDK, SDK, cache restore and configuration (WF-06).
**Pitfall:** an out-of-memory kill looks like a flaky failure; watch for exit 137 before adding forks or workers.

### GRADLE-06: Keep Kotlin/Native's caches and dependencies between runs.

- Applies: gradle
- Level: should
- Source: https://kotlinlang.org/docs/native-improving-compilation-time.html

Cache `~/.konan` (the toolchain and the platform libraries' caches) keyed on the Kotlin version; leave `kotlin.native.cacheKind` at its default; build only the targets the job needs (no `linkRelease*` on pull requests unless they are what is checked).

### GRADLE-07: Prefer incremental and cache-friendly Kotlin compilation settings.

- Applies: gradle
- Level: should
- Source: https://kotlinlang.org/docs/gradle-compilation-and-caches.html

Keep incremental compilation on and the Kotlin daemon as the execution strategy; avoid `clean` in CI scripts; retry dependency downloads (`systemProp.org.gradle.internal.repository.max.retries`) rather than failing on a burst of HTTP 429 from an empty cache.
