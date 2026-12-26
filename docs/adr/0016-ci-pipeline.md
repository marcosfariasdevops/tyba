# 0016: CI is the only gate, and it builds only what a change affects

Status: accepted

## Context
Checks that nobody runs locally and a gate that takes 20 minutes both fail: contributors skip the first and wait on the second. Most pull requests touch one module or only docs, yet a full build runs every module's tests, lint and screenshots, and a single sequential job makes wall time the sum of its parts.

## Decision
- `.github/workflows/ci.yml` is the gate, for every pull request (drafts included) and every push to `dev` and `master`. Branch protection requires one `check` job. Gradle checks never run locally; the pre-push hook runs the second-long checks and compiles the affected modules, and one module's filtered tests may run by hand (`docs/testing.md`).
- The `checks` job runs the seconds-long checks first; static analysis, JVM tests, Android unit tests, goldens, Android lint and the iOS compile then run side by side, as does the Isolated Projects job, which only configures the full check task graph.
- `check` passes when every job passed or had nothing to do; a job skipped or cancelled with tasks to run fails it (`scripts/ci/gate.sh`).
- A pull request into a milestone's integration branch (`milestone/*`) runs a light gate: `checks`, static analysis, Android lint, the iOS compile and two compile jobs, the JVM one with its tests and the Android one ([ADR 0024](0024-milestone-integration-branches.md)). The branch's pull request into `dev` runs the full gate, which a later merge does not cancel.
- On a pull request only affected modules are built, mapped from changed files by a tested script; an unknown path runs everything. A push to `master` runs every module; a push to `dev` skips Gradle when no Gradle-read path changed, and runs every module otherwise.
- Gradle state is cached in the Actions cache; slow checks (fuzzing, mutation testing, release builds, desktop packages, the iOS simulator) run nightly.
- The jobs, the mapping, caching, the nightly workflow and the measurements are in [docs/testing.md](../testing.md) and [docs/build-performance.md](../build-performance.md).

## Alternatives
- One `check` job: wall time was the sum of detekt and the tests.
- A `paths:` filter on the workflow: the job would not run and the required check would never report.
- A coverage ratchet over affected modules only: the numbers would be wrong.
- Gradle's up-to-date checks alone: a cancelled or failed earlier run reruns every module.

## Consequences
- A docs-only pull request finishes in seconds; a one-module change skips the other modules' lint and screenshots.
- A wrong mapping skips checks silently; the mapping's tests cover each rule.
- Each job pays its own setup and compiles what its tasks need.
- The caches share the repository's quota and can be evicted.
