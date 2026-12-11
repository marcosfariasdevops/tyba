# 0016: CI is the only gate, and it builds only what a change affects

Status: accepted

## Context
Checks that nobody runs locally and a gate that takes 20 minutes both fail: contributors skip the first and wait on the second. Most pull requests touch one module or only docs, yet a full build runs every module's tests, lint and screenshots. A single Gradle job runs detekt, tests and Android lint one after the other, so wall time is their sum, and a formatting finding waits for compiles.

## Decision
`.github/workflows/ci.yml` is the gate. It runs on every pull request, drafts included, and on every push to `dev` and `master`, on `ubuntu-24.04` runners. Branch protection on `dev` and `master` requires the `check` job. A newer push to a pull request cancels its running job; a push to `dev` or `master` runs to the end, since the release waits for `master`'s run.

Jobs:
- **`checks`** runs the checks that take seconds: Conventional Commits lint and `scripts/check/test-commits.sh` (a `test(...)` commit changes only tests) over the pull request's commits; gitleaks (pinned version and hash) over those commits, or the whole history on a push; `scripts/check/docs.sh`; `scripts/check/agents.sh`; the self-tests of `scripts/ci/affected.sh` and `scripts/ci/nightly.sh`. The doc check and the self-tests pass at once when nothing they read changed. It then prints, through `scripts/ci/affected.sh`, the Gradle tasks of each job below.
- **`static`**: `spotlessCheck`, then `detektChecks` in a second call, so a formatting finding fails before detekt compiles.
- **`tests`**: `check coverageRatchet` without detekt and lint. It installs the X11 and OpenGL libraries the desktop tests need when the image lacks them.
- **`lint`**: Android Lint of the affected Android modules.
- **`check`** passes when the other jobs each passed or were skipped, so a job skipped because a change does not affect it never leaves a pull request waiting.
- **`dependency-submission`** runs on pushes only, outside the gate, to feed Dependabot's graph without a cache.

The three Gradle jobs run side by side, each on its own 4-core runner, so wall time is the longest of them. Failed jobs upload their reports and screenshot diffs.

**Affected modules.** On a pull request `scripts/ci/affected.sh` maps the changed files to tasks: files Gradle does not read (docs, most of `scripts/`, `packaging/`, `.claude/`, the nightly and release workflows) run no Gradle; a file in a module runs that module and every module depending on it, and always `:testing` (Konsist reads every module's sources); `config/coverage/floors.properties` adds only `coverageRatchet` and `config/detekt/` only `detektChecks`; any unknown or global path (root build files, `gradle/`, `build-logic/`, the rest of `config/`, `ci.yml`, `scripts/ci/`) runs everything. `coverageRatchet` reads every measured module, because Kover's merged report credits classes with every module's tests; unaffected modules come from the build cache. A push runs every module.

**Caching.** `.github/actions/gradle` installs the pinned Temurin JDK (`scripts/ci/jdk.sh`), Gradle (`setup-gradle` with the basic provider and its cache disabled, so no proprietary cache code runs) and the pinned Android SDK (`scripts/ci/android-sdk.sh`). `actions/cache` keeps two entries per job: the Gradle home, keyed by the build files' hash, and the build cache with the configuration cache and `build-logic`'s execution history, saved every run and restored from the job's newest entry on the same branch, then the base branch. `GRADLE_ENCRYPTION_KEY` lets Gradle encrypt and reuse the configuration cache. Test tasks are cacheable (`kotlin.tests.individualTaskReports=true`, so a failing test fails its own task and a failure is never stored). Configuring reads no git state, so a new commit keeps a configuration entry. Measurements are in [build performance](../build-performance.md).

**Nightly** (`.github/workflows/nightly.yml`, 05:00 UTC on `dev`, and by hand): fuzzing every night with its corpus in the Actions cache; release builds (R8 and ProGuard) and PIT only when `dev` changed the modules they cover since they last passed, state kept by `scripts/ci/nightly.sh` in the Actions cache; PIT runs the changed groups, the one tried longest ago first, and stops starting groups after 40 minutes.

Workflows pin every action by commit SHA, keep a read-only token except where a job uploads, and check out without credentials. Hooks in `scripts/hooks` run only second-long checks; Gradle checks never run locally.

## Alternatives
- One `check` job: wall time was 12 to 21 minutes, the sum of detekt and the tests.
- A `paths:` filter on the workflow: the job would not run and the required check would never report.
- A coverage ratchet over affected modules only: the numbers would be wrong.
- Gradle's up-to-date checks alone: a cancelled or failed earlier run reruns every module, and lint of every module still runs.

## Consequences
- A docs-only pull request finishes in seconds; a one-module change skips the other libraries' lint and screenshots.
- A wrong mapping skips checks silently. Unknown paths count as global and `affected-test.sh` covers each rule; a module build file that reads another module's files without a project dependency needs a rule by hand.
- Each job pays its own setup (about 40 s) and compiles what its tasks need.
- The caches share the repository's 10 GB; GitHub evicts the least recently used. `actions/cache` uploads a whole Gradle home when a build file changes.
- A scheduled workflow stops after 60 days without repository activity.
